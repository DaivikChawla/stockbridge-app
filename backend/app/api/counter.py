"""The counter flow: heard lines (Auto mode), UPI payments, Manual mode bills and the owner's one tap.

ARCHITECTURE §10 a–d; matching rules in app/capture_flow.py. Only the shop's owner and its counter helpers use
these (bills belong to the shop, §8.1). Heard lines need a live `microphone` consent and payments a live
`notification_access` consent (§8.3). Every write takes an `Idempotency-Key`.
"""
from __future__ import annotations

import time
import uuid
from datetime import datetime, timedelta

from fastapi import APIRouter, Depends, Request, status
from fastapi.requests import HTTPConnection
from sqlalchemy import any_, delete, or_, update
from sqlmodel import col, select

from app import capture_flow as cf
from app.api.sales import _out
from app.authz import HELPER, OWNER, Principal, get_shop, principal
from app.config import get_settings
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.tables import CounterLine, CounterSession, KhataEntry, PaymentEvent, Route, Sale, Shop
from app.schemas import (
    CounterClose,
    CounterEdit,
    CounterLineOut,
    CounterOut,
    DemoLineOut,
    HeardIn,
    HeardOut,
    ManualSaleIn,
    ParsedLineOut,
    ParseIn,
    ParseOut,
    PaymentIn,
    PaymentOut,
    SaleAnswer,
    SaleOut,
)
from app.seed.demo_data import DEMO_LINES, SAMPLE_SALES
from app.writes import EventDraft, IdempotencyKey, begin_idempotent, body_hash, route_write
from capture import checksum, upi
from capture.capture import Line

# A sale whose phone time is this far behind the server waited in the outbox (the phone was offline).
OUTBOX_LATE = timedelta(minutes=2)

router = APIRouter(prefix="/v1", tags=["counter"])


async def counter_shop(p: Principal, shop_id: uuid.UUID) -> Shop:
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    if not p.reads_bill_lines:
        raise forbidden()  # JanAI Café helpers onboard and count stock; they never see bills
    return shop


def _ms(t0: float) -> int:
    return int((time.perf_counter() - t0) * 1000)


async def counter_out(p: Principal, shop: Shop) -> CounterOut:
    s = p.session
    cs = (await s.exec(select(CounterSession).where(CounterSession.shop_id == shop.id,
                                                    CounterSession.status == "open"))).first()
    rows = await cf.pool(s, shop.id, utcnow(), lock=False)
    cash = None
    if rows:
        cat = await cf.load_catalogue(s, p.distributor_id)
        res = checksum.reconcile(cf.as_lines(rows), None, catalogue=cat)
        cash = res.heard_total if res.status == "cash_confirm" else None
    return CounterOut(session_id=cs.id if cs else None, status=cs.status if cs else None,
                      lines=[CounterLineOut.model_validate(r) for r in rows], cash_total_paise=cash)


async def sale_out(p: Principal, sale: Sale) -> SaleOut:
    return (await _out(p, [sale]))[0]


@router.get("/counter/demo-lines", response_model=list[DemoLineOut], operation_id="list_demo_lines",
            responses=responses(401, 404))
async def demo_lines(p: Principal = Depends(principal)) -> list[DemoLineOut]:
    """Demo mode only: the server's own typed lines for the demo panel; send one as `ManualSaleIn.demo_line`. 404
    outside demo mode."""
    if not get_settings().demo_mode:
        raise not_found("demo lines")
    return [DemoLineOut(id=i, text=t, paid_paise=None if rupees is None else rupees * 100)
            for i, (t, rupees) in enumerate(SAMPLE_SALES)]


@router.get("/counter/{shop_id}", response_model=CounterOut, operation_id="get_counter",
            responses=responses(401, 403, 404))
async def get_counter(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> CounterOut:
    """The open counter session: heard lines not yet on a bill, and the cash total if every pack is known."""
    return await counter_out(p, await counter_shop(p, shop_id))


async def add_heard(conn: HTTPConnection, p: Principal, shop: Shop, text: str, utterance_id: str,
                    stt_ms: int | None = None, idem=None) -> HeardOut:
    """One final transcript, from the phone (device path) or from Sarvam (the speech socket). The line is heard at
    the server's clock on arrival, before the parse: a payment that came in while the words were being parsed is
    still after them (task 36)."""
    received = utcnow()
    async with cf.parsing(shop.id, received):  # a payment arriving meanwhile waits for these lines (task 36)
        return await _add_heard(conn, p, shop, text, utterance_id, stt_ms, idem, received)


async def _add_heard(conn: HTTPConnection, p: Principal, shop: Shop, text: str, utterance_id: str,
                     stt_ms: int | None, idem, received: datetime) -> HeardOut:
    t0 = time.perf_counter()
    await cf.require_consent(p.session, shop.id, "microphone")
    cat = await cf.load_catalogue(p.session, p.distributor_id)
    await p.session.commit()  # hold no pooled connection while the LLM thinks
    parsed = await cf.parse_text(text, cat)

    async def mutate(route: Route) -> tuple[HeardOut, list[EventDraft]]:
        s = p.session
        await s.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        now = received
        cleared = (await s.exec(select(CounterSession.id).where(
            CounterSession.shop_id == shop.id, CounterSession.status == "cleared",
            or_(CounterSession.closed_at >= received,
                utterance_id == any_(CounterSession.cleared_utterance_ids))))).first()
        if cleared is not None:
            return HeardOut(counter=await counter_out(p, shop), parser=parsed.parser, sale=None,
                            timings_ms={"parse_ms": parsed.parse_ms}), []
        events: list[EventDraft] = []
        if parsed.fallback:
            events.append(cf.step_event(route, shop.id, "parse", "llm", "rules", "llm_unavailable"))
        seen = (await s.exec(select(CounterLine.id).where(CounterLine.shop_id == shop.id,
                                                          CounterLine.utterance_id == utterance_id))).first()
        sale = None
        if seen is None and (parsed.lines or parsed.removals):
            if parsed.removals:
                open_rows = list((await s.exec(
                    select(CounterLine)
                    .where(CounterLine.shop_id == shop.id, col(CounterLine.sale_id).is_(None),
                           CounterLine.heard_at >= now - cf.POOL_BEFORE, CounterLine.heard_at <= now,
                           cf.same_turn(shop.id, now))
                    .order_by(col(CounterLine.heard_at).desc(), col(CounterLine.position).desc())
                    .with_for_update()
                )).all())
                for rem in parsed.removals:
                    need = rem.qty
                    rem_set = set(rem.candidates)
                    for row in open_rows:
                        if row.qty <= 0 or not (rem_set & set(row.candidates)):
                            continue
                        if row.qty > need:
                            row.qty -= need
                            s.add(row)
                            need = 0
                            break
                        need -= row.qty
                        row.qty = 0
                        await s.delete(row)
                events.append(counter_changed(shop))
            new: list[CounterLine] = []
            if parsed.lines:
                cs = await cf.open_session(s, shop, now)
                new = [CounterLine(distributor_id=p.distributor_id, shop_id=shop.id, session_id=cs.id,
                                   utterance_id=utterance_id, position=i, qty=ln.qty, candidates=ln.candidates,
                                   heard=ln.heard or None, parser=ln.source, heard_at=now)
                       for i, ln in enumerate(parsed.lines)]
                for row in new:
                    s.add(row)
                cs.last_heard_at = cs.updated_at = max(cs.last_heard_at, now)
                s.add(cs)
            await s.flush()
            # A payment whose late window passed with nothing heard gets its flagged bill now: the counter hears
            # someone soon after, so the last payment of a busy spell is not left waiting until the next payment.
            events += await cf.close_expired(p, shop, route, cat, now)
            more, sale = await cf.retry_waiting_payments(p, shop, route, cat, now,
                                                         {r.id for r in new} if new else None)
            events += more
        timings = {"parse_ms": parsed.parse_ms, "save_ms": _ms(t0) - parsed.parse_ms}
        if stt_ms is not None:
            timings = {"stt_final_ms": stt_ms, **timings}
        out = HeardOut(counter=await counter_out(p, shop), parser=parsed.parser, fallback=parsed.fallback,
                       sale=await sale_out(p, sale) if sale is not None else None, timings_ms=timings)
        return out, events

    async def mic_now() -> None:  # a consent withdrawn while the words were parsed stops the write and any replay
        await cf.require_consent(p.session, shop.id, "microphone")

    out = await route_write(conn, p, shop.route_id, mutate, idem, guard=mic_now)  # type: ignore[arg-type]
    out.timings_ms["total_ms"] = _ms(t0)
    cf.log_latency("heard", shop.id, out.timings_ms)
    return out


async def replace_heard(conn: HTTPConnection, p: Principal, shop: Shop, base_utterance_id: str,
                        parts: list[tuple[str, str]], stt_ms: int | None = None) -> HeardOut | None:
    """p110: atomically replace one unbilled utterance with speaker-split utterances under the route lock.
    Returns None (leaving everything untouched) if any base line is already on a bill, cleared, or missing."""
    t0 = time.perf_counter()
    received = utcnow()
    await cf.require_consent(p.session, shop.id, "microphone")
    cat = await cf.load_catalogue(p.session, p.distributor_id)
    await p.session.commit()  # hold no pooled connection while parsing
    parsed_parts: list[tuple[str, cf.Parsed]] = []
    for uid, text in parts:
        if text.strip():
            parsed_parts.append((uid, await cf.parse_text(text, cat)))
    if not any(pr.lines for _, pr in parsed_parts):
        return None

    async def mutate(route: Route) -> tuple[HeardOut | None, list[EventDraft]]:
        s = p.session
        await s.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        cleared = (await s.exec(select(CounterSession.id).where(
            CounterSession.shop_id == shop.id, CounterSession.status == "cleared",
            or_(CounterSession.closed_at >= received,
                base_utterance_id == any_(CounterSession.cleared_utterance_ids))))).first()
        if cleared is not None:
            return None, []
        base_rows = list((await s.exec(
            select(CounterLine)
            .where(CounterLine.shop_id == shop.id, CounterLine.utterance_id == base_utterance_id)
            .with_for_update()
        )).all())
        if not base_rows or any(r.sale_id is not None for r in base_rows):
            return None, []
        heard_at = min(r.heard_at for r in base_rows)
        session_id = base_rows[0].session_id
        for row in base_rows:
            await s.delete(row)
        events: list[EventDraft] = [counter_changed(shop)]
        new: list[CounterLine] = []
        fallback_label: str | None = None
        parse_ms = 0
        parser_label = "rules"
        for part_idx, (uid, pr) in enumerate(parsed_parts):
            parse_ms += pr.parse_ms
            if pr.fallback:
                fallback_label = pr.fallback
                events.append(cf.step_event(route, shop.id, "parse", "llm", "rules", "llm_unavailable"))
            if pr.parser != "rules":
                parser_label = pr.parser
            seen = (await s.exec(select(CounterLine.id).where(CounterLine.shop_id == shop.id,
                                                              CounterLine.utterance_id == uid))).first()
            if seen is None and pr.lines:
                part_at = heard_at + timedelta(microseconds=part_idx)
                rows = [CounterLine(distributor_id=p.distributor_id, shop_id=shop.id, session_id=session_id,
                                    utterance_id=uid, position=i, qty=ln.qty, candidates=ln.candidates,
                                    heard=ln.heard or None, parser=ln.source, heard_at=part_at)
                        for i, ln in enumerate(pr.lines)]
                for row in rows:
                    s.add(row)
                new.extend(rows)
        await s.flush()
        now = utcnow()
        events += await cf.close_expired(p, shop, route, cat, now)
        more, sale = await cf.retry_waiting_payments(p, shop, route, cat, now,
                                                     {r.id for r in new} if new else None)
        events += more
        timings = {"parse_ms": parse_ms, "save_ms": _ms(t0) - parse_ms}
        if stt_ms is not None:
            timings = {"stt_final_ms": stt_ms, **timings}
        out = HeardOut(counter=await counter_out(p, shop), parser=parser_label, fallback=fallback_label,
                       sale=await sale_out(p, sale) if sale is not None else None, timings_ms=timings)
        return out, events

    async def mic_now() -> None:
        await cf.require_consent(p.session, shop.id, "microphone")

    out = await route_write(conn, p, shop.route_id, mutate, None, guard=mic_now)  # type: ignore[arg-type]
    if out is not None:
        out.timings_ms["total_ms"] = _ms(t0)
        cf.log_latency("heard_split_replace", shop.id, out.timings_ms)
    return out


@router.post("/counter/{shop_id}/heard", response_model=HeardOut, operation_id="add_heard",
             responses=responses(401, 403, 404, 409, 422))
async def post_heard(request: Request, shop_id: uuid.UUID, body: HeardIn, idempotency_key: IdempotencyKey = None,
                     p: Principal = Depends(principal)) -> HeardOut:
    """Auto mode, device path: a final result from the phone's on-device speech recognizer. Free; the default.
    Parsed against this shop's catalogue; if a payment is waiting for these words, its bill closes now."""
    shop = await counter_shop(p, shop_id)
    # A replay is returned only after the microphone consent is checked under the route lock (task 24b).
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()), early=False)
    return await add_heard(request, p, shop, body.text, body.utterance_id, idem=idem)


def counter_changed(shop: Shop) -> EventDraft:
    return EventDraft(type="counter.changed", entity="shop", entity_id=str(shop.id),
                      audiences=[f"shop:{shop.id}"], payload={"shop_id": str(shop.id)})


@router.post("/counter/{shop_id}/edit", response_model=CounterOut, operation_id="edit_counter",
             responses=responses(401, 403, 404, 409, 422))
async def edit_counter(request: Request, shop_id: uuid.UUID, body: CounterEdit, idempotency_key: IdempotencyKey = None,
                       p: Principal = Depends(principal)) -> CounterOut:
    """Apply owner edits to the same pool used by cash and UPI. Existing bills are kept intact."""
    at = utcnow()
    shop = await counter_shop(p, shop_id)
    if body.clear == bool(body.quantities) or (body.utterance_ids and not body.clear):
        raise ApiError(422, "counter_edit_required", "Choose either Clear bill or quantities to edit")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[CounterOut, list[EventDraft]]:
        s = p.session
        await s.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        free = (CounterLine.shop_id == shop.id, col(CounterLine.sale_id).is_(None))
        if body.clear:
            await s.exec(delete(CounterLine).where(
                *free, or_(CounterLine.heard_at <= at, col(CounterLine.utterance_id).in_(body.utterance_ids))))
            await s.exec(update(CounterSession).where(
                CounterSession.shop_id == shop.id, CounterSession.status == "open",
                CounterSession.last_heard_at <= at).values(status="expired", closed_at=at, updated_at=at))
            s.add(CounterSession(distributor_id=p.distributor_id, shop_id=shop.id, status="cleared",
                                 opened_at=at, last_heard_at=at, closed_at=at,
                                 cleared_utterance_ids=body.utterance_ids))
        else:
            rows = list((await s.exec(select(CounterLine).where(
                *free, col(CounterLine.id).in_(body.quantities), CounterLine.heard_at >= at - cf.POOL_BEFORE,
                cf.same_turn(shop.id, at))
                .with_for_update())).all())
            if len(rows) != len(body.quantities):
                raise ApiError(409, "counter_changed", "These lines changed; show the counter again")
            for row in rows:
                if qty := body.quantities[row.id]:
                    row.qty = qty
                    s.add(row)
                else:
                    await s.delete(row)
        await s.flush()
        return await counter_out(p, shop), [counter_changed(shop)]

    return await route_write(request, p, shop.route_id, mutate, idem)


@router.post("/counter/{shop_id}/close", response_model=SaleOut, status_code=status.HTTP_201_CREATED,
             operation_id="close_counter_cash", responses=responses(401, 403, 404, 409, 422))
async def close_cash(request: Request, shop_id: uuid.UUID, body: CounterClose, idempotency_key: IdempotencyKey = None,
                     p: Principal = Depends(principal)) -> SaleOut:
    """Auto mode, cash: the lines the owner saw (`line_ids`, from `GET /counter`) become a cash bill at the total
    they saw. A line taken or added meanwhile, or another total → 409, and the phone shows the counter again."""
    shop = await counter_shop(p, shop_id)
    if not body.owner_confirmed:
        raise ApiError(422, "owner_confirmation_required", "A cash bill needs the owner's confirmation")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    cat = await cf.load_catalogue(p.session, p.distributor_id)

    async def mutate(route: Route) -> tuple[SaleOut, list[EventDraft]]:
        s = p.session
        want = list(dict.fromkeys(body.line_ids))
        rows = list((await s.exec(select(CounterLine).where(CounterLine.shop_id == shop.id,
                                                            col(CounterLine.id).in_(want),
                                                            cf.same_turn(shop.id, utcnow()))
                                  .order_by(CounterLine.heard_at, CounterLine.position).with_for_update())).all())
        if len(rows) != len(want) or any(r.sale_id is not None for r in rows):
            raise ApiError(409, "counter_changed", "These lines changed; show the counter again")
        res = checksum.reconcile(cf.as_lines(rows), None, catalogue=cat)
        if res.status == "cash_confirm" and res.heard_total != body.total_paise:
            raise ApiError(409, "total_changed", "The total changed; show the counter again")
        sale = cf.new_sale(p, shop, mode="auto", parser=cf.pool_parser(rows), paid=None, source="cash",
                           key=idempotency_key or uuid.uuid4())
        events = await cf.write_bill(s, route, sale, res, cf.as_lines(rows))
        await cf.consume(s, rows, res, sale)
        return await sale_out(p, sale), events

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201)


@router.post("/payments/notification", response_model=PaymentOut, operation_id="post_payment_notification",
             responses=responses(401, 403, 404, 409, 422))
async def payment_notification(request: Request, body: PaymentIn, idempotency_key: IdempotencyKey = None,
                               p: Principal = Depends(principal)) -> PaymentOut:
    """A UPI 'received' notification closes the bill (Auto mode). The amount is the checksum: match → saved;
    two packs fit → needs_answer with one question; nothing fits → flagged (the bill holds the words it was checked
    against). Nothing heard yet → `waiting` and `prompt_manual`: words in the next 90 s still close it (after 30 s
    as a confirm question); words that don't add up make it a flagged bill at once, and a payment still waiting when
    the next one arrives gets an empty flagged bill, so every payment ends on a bill. Only words heard after the
    previous payment count. The same notification twice → the first result. Debits, requests and offers →
    `ignored`. Raw `text` (demo mode only) is parsed here, never stored."""
    t0 = time.perf_counter()
    arrived = utcnow()  # the payment's time: words heard after it are the next customer's
    shop = await counter_shop(p, body.shop_id)
    await cf.require_consent(p.session, shop.id, "notification_access")
    amount, app_name, ref = body.amount_paise, body.upi_app, None
    if body.text is not None:
        # The phone drops the payer's name before sending (ARCHITECTURE §8.2). Raw text is for testing the
        # server's copy of the parser, so it is accepted only in demo mode, parsed in memory and never stored.
        if not get_settings().demo_mode:
            raise ApiError(422, "raw_text_not_accepted", "Send amount_paise and upi_app; raw text is demo only")
        got = upi.parse(body.text, body.package, body.title)
        if got is None:
            return PaymentOut(status="ignored", payment_id=None, amount_paise=None, upi_app=None, sale=None)
        amount, app_name, ref = got.amount_paise, got.upi_app, got.ref
    if amount is None or app_name is None:
        raise ApiError(422, "payment_unreadable", "Send amount_paise and upi_app, or the notification text")
    if app_name == "simulated" and not get_settings().demo_mode:
        # A Simulated alert is a demo tool: outside demo mode it would close a real basket with no money (task 24c).
        raise ApiError(422, "demo_only", "Simulated payments work only in demo mode")
    digest = body.notification_hash or cf.notification_hash(app_name, amount, ref, body.posted_at)
    # A replay is returned only after the alerts consent is checked again under the route lock (task 24b).
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()), early=False)
    if cf.parse_running(shop.id, arrived):
        await p.session.commit()  # hold no pooled connection while waiting
        # Payments that wait bill in the order they arrived (a lock serves its waiters first come, first served).
        order = cf.payment_order(shop.id)
        await order.acquire()
        try:
            await cf.wait_for_parses(shop.id, arrived)  # words said before paying are still being parsed: bill with them
            return await _record_payment(request, p, shop, body, amount, app_name, digest, idem, arrived, t0)
        finally:
            order.release()
    return await _record_payment(request, p, shop, body, amount, app_name, digest, idem, arrived, t0)


async def _record_payment(request: Request, p: Principal, shop: Shop, body: PaymentIn, amount: int, app_name: str,
                          digest: str, idem, arrived: datetime, t0: float) -> PaymentOut:
    cat = await cf.load_catalogue(p.session, p.distributor_id)

    async def mutate(route: Route) -> tuple[PaymentOut, list[EventDraft]]:
        s = p.session
        t_lock = time.perf_counter()
        simulated = app_name == "simulated"
        # The same alert twice: the same hash, or (posted again by the UPI app with a new key) the same amount, app and
        # phone time to the millisecond, which two real payments never share (task 36).
        dup = (await s.exec(select(PaymentEvent).where(
            PaymentEvent.shop_id == shop.id,
            (PaymentEvent.notification_hash == digest)
            | ((PaymentEvent.amount_paise == amount) & (PaymentEvent.upi_app == app_name)
               & (PaymentEvent.posted_at == body.posted_at))))).first()
        if dup is not None:
            sale = await s.get(Sale, dup.sale_id) if dup.sale_id else None
            return PaymentOut(status=sale.status if sale else "waiting", payment_id=dup.id,  # type: ignore[arg-type]
                              amount_paise=dup.amount_paise, upi_app=dup.upi_app,
                              sale=await sale_out(p, sale) if sale else None, simulated=simulated), []
        now = utcnow()
        # Earlier payments still with no bill get theirs first (flagged), so this payment's pool starts clean.
        events = await cf.close_expired(p, shop, route, cat, now)
        pay = PaymentEvent(distributor_id=p.distributor_id, shop_id=shop.id, amount_paise=amount, upi_app=app_name,
                           posted_at=body.posted_at, notification_hash=digest, created_at=min(arrived, now))
        s.add(pay)
        await s.flush()
        # The heard words are the mic's: with its consent withdrawn they never make a bill; the payment waits for
        # Manual mode instead (task 24b).
        sale = None
        if await cf.consent_live(s, shop.id, "microphone"):
            sale, billed = await cf.bill_new_payment(p, shop, route, pay, cat)
            events += billed
        t_check = time.perf_counter()
        if sale is None:
            events.append(cf.step_event(route, shop.id, "capture", "auto", "manual", "nothing_heard"))
            return PaymentOut(status="waiting", payment_id=pay.id, amount_paise=amount, upi_app=app_name, sale=None,
                              prompt_manual=True, simulated=simulated), events
        timings = {"lock_wait_ms": int((t_lock - t0) * 1000), "checksum_ms": int((t_check - t_lock) * 1000),
                   "save_ms": _ms(t_check)}
        return PaymentOut(status=sale.status, payment_id=pay.id, amount_paise=amount,  # type: ignore[arg-type]
                          upi_app=app_name, sale=await sale_out(p, sale), simulated=simulated,
                          timings_ms=timings), events

    async def alerts_now() -> None:
        await cf.require_consent(p.session, shop.id, "notification_access")

    out = await route_write(request, p, shop.route_id, mutate, idem, guard=alerts_now)
    out.timings_ms["total_ms"] = _ms(t0)
    cf.log_latency("payment", shop.id, out.timings_ms)
    return out


@router.post("/sales", response_model=SaleOut, status_code=status.HTTP_201_CREATED, operation_id="create_sale",
             responses=responses(401, 403, 404, 409, 422))
async def create_manual_sale(request: Request, body: ManualSaleIn, idempotency_key: IdempotencyKey = None,
                             p: Principal = Depends(principal)) -> SaleOut:
    """Manual mode: the owner says the items (`text`) or taps tiles (`items`), plus the amount. Same checksum:
    match → saved, ask → needs_answer, mismatch → flagged. Cash (`paid_paise` null) needs `owner_confirmed`.
    With `payment_id` (from a `waiting` payment) or `notification_hash`, that payment is tied to this bill, so it
    never gets a second, Auto mode bill; the amounts must agree. A payment whose Auto bill was flagged, or asks a
    question nobody answered, is taken over: this bill replaces it (same bill id). Any other bill on it → 409
    `payment_used`."""
    shop = await counter_shop(p, body.shop_id)
    if [body.text, body.items, body.demo_line].count(None) != 2:
        raise ApiError(422, "items_or_text", "Send either text or items")
    if body.demo_line is not None:
        check_demo_line(body, get_settings().demo_mode)
    if (body.payment_source == "simulated_upi" or body.upi_app == "simulated") and not get_settings().demo_mode:
        raise ApiError(422, "demo_only", "Simulated payments work only in demo mode")
    cash = body.payment_source == "cash"
    if cash != (body.paid_paise is None):
        raise ApiError(422, "paid_mismatch", "A cash bill has no paid_paise; a UPI bill must have one")
    if cash and not body.owner_confirmed:
        raise ApiError(422, "owner_confirmation_required", "A cash bill needs the owner's confirmation")
    if body.khata_label is not None and not cash:
        raise ApiError(422, "khata_needs_cash", "Only a bill not paid by UPI can go on khata")
    # Captured data needs its consent, checked here (before a replay is returned) and again under the route lock:
    # spoken words need the microphone consent, a payment from an alert the notification consent (task 21).
    kinds = manual_sale_consents(body, get_settings().demo_mode)
    for kind in kinds:
        await cf.require_consent(p.session, shop.id, kind)
    cat = await cf.load_catalogue(p.session, p.distributor_id)
    if body.items is not None:
        unknown = [i.item_id for i in body.items if i.item_id not in cat.by_id]
        if unknown:
            raise ApiError(422, "unknown_item", "Not in this shop's catalogue", ", ".join(unknown))
        lines, parser = [Line(i.qty, [i.item_id], "") for i in body.items], "tiles"
    else:
        await p.session.commit()  # hold no pooled connection while the LLM thinks
        # A demo line is parsed as the server's own words; the client sends only its number (task 24b).
        words = DEMO_LINES[body.demo_line] if body.demo_line is not None else body.text
        # The demo lines are fixtures: the rule parser reads them the same way every time, so the story amount the
        # panel pre-fills always matches on stage (task 24c). Owners' words still go to the LLM first.
        parsed = await cf.parse_text(words or "", cat, use_llm=body.demo_line is None)
        lines, parser = parsed.lines, parsed.parser
    # A bill that references a payment, or whose captured data needs a consent, is replayed only after the consent
    # guard, under the route lock (tasks 24 and 24b): what the payment really is decides the consent, not the label on
    # the request, and a consent withdrawn while the words were being parsed is seen before a stored bill returns.
    referenced = body.payment_id is not None or body.notification_hash is not None or bool(kinds)
    # `typed` is left out of the digest when false, so an outbox retry written before task 24 keeps its digest.
    # `demo_line` likewise when unset (task 24b).
    left_out = ({"typed"} if not body.typed else set()) | ({"demo_line"} if body.demo_line is None else set())
    digest = body_hash(body.model_dump_json(exclude=left_out or None))
    # The total is checked only for a new write (in `mutate`), so the early lookup may return a committed bill first.
    idem = await begin_idempotent(p, request, idempotency_key, digest, early=not referenced)
    res = checksum.reconcile(lines, body.paid_paise, catalogue=cat)

    async def mutate(route: Route) -> tuple[SaleOut, list[EventDraft]]:
        s = p.session
        # Only a new write checks the total (task 24b): a committed retry got its stored bill back before this runs,
        # even if a price or the parse changed since.
        if cash and body.confirmed_total_paise is not None and res.status == "cash_confirm" \
                and res.heard_total != body.confirmed_total_paise:
            raise ApiError(409, "total_changed", "The total changed; check the bill again")
        pay = None
        if body.payment_id or body.notification_hash:
            q = select(PaymentEvent).where(PaymentEvent.shop_id == shop.id)
            q = q.where(PaymentEvent.id == body.payment_id) if body.payment_id else \
                q.where(PaymentEvent.notification_hash == body.notification_hash)
            pay = (await s.exec(q.with_for_update())).first()
            if body.payment_id and pay is None:
                raise not_found("payment")
            if pay is not None:
                cf.refuse_simulated_off(upi_app=pay.upi_app)  # a stored Simulated alert, demo mode now off
            if pay is not None and pay.amount_paise != body.paid_paise:
                raise ApiError(422, "payment_amount_differs", "paid_paise is not this payment's amount")
        held = await s.get(Sale, pay.sale_id) if pay is not None and pay.sale_id is not None else None
        if pay is not None and pay.sale_id is not None and not cf.manual_may_take(held):
            raise ApiError(409, "payment_used", "This payment is already on a bill")
        if held is not None:
            # The payment's Auto bill didn't add up (or asks a question nobody answered) and nobody has touched it:
            # this Manual bill takes it over (task 36),
            # the same bill row, so the payment never has two bills. The heard lines stay on it: they were this
            # customer's words and must not join the next bill.
            sale = (await s.exec(select(Sale).where(Sale.id == held.id).with_for_update()
                                 .execution_options(populate_existing=True))).one()
            sale.mode, sale.parser, sale.created_by_user_id = "manual", parser, p.id
            events = await cf.write_bill(s, route, sale, res, lines, update=True)
        else:
            sale = cf.new_sale(p, shop, mode="manual", parser=parser, paid=body.paid_paise,
                               source=body.payment_source, key=idempotency_key or uuid.uuid4(),
                               created=body.client_created_at)
            events = await cf.write_bill(s, route, sale, res, lines)
        late = body.client_created_at is not None and utcnow() - body.client_created_at > OUTBOX_LATE
        if body.demo_line is not None and sale.status != "flagged" and not late:
            # The demo line stands in for the basket the phone just heard, so those words are done: left in the pool,
            # they would join the next customer's payment and ask the wrong question (task 32).
            await cf.put_on_bill(s, await cf.pool(s, shop.id, utcnow()), sale)
        if late:
            # Made while the phone was offline and sent from its outbox on reconnect (drill a): a trace line.
            events.append(cf.step_event(route, shop.id, "sync", "outbox", "server", "offline"))
        if (pay is not None or body.notification_hash) and body.paid_paise is not None:
            if pay is None:
                pay = PaymentEvent(distributor_id=p.distributor_id, shop_id=shop.id, amount_paise=body.paid_paise,
                                   upi_app=new_payment_app(body),
                                   posted_at=body.client_created_at or utcnow(),
                                   notification_hash=body.notification_hash)
            pay.sale_id = sale.id
            s.add(pay)
        if body.khata_label is not None:
            if sale.status != "cash_confirmed":
                raise ApiError(409, "total_changed", "Confirm the total before it goes on khata")
            s.add(KhataEntry(distributor_id=p.distributor_id, shop_id=shop.id, customer_label=body.khata_label,
                             amount_paise=sale.total_paise, sale_id=sale.id, noted_at=sale.client_created_at,
                             source="tap", created_by_user_id=p.id))
        return await sale_out(p, sale), events

    async def consent_now() -> None:
        # Under the route lock, before a stored response is returned and before anything is written: the request's
        # own captured data, and what a referenced payment really is (the label on the request is not proof).
        need = set(kinds)
        if body.payment_id is not None or body.notification_hash is not None:
            q = select(PaymentEvent.upi_app).where(PaymentEvent.shop_id == shop.id)
            q = q.where(PaymentEvent.id == body.payment_id) if body.payment_id else \
                q.where(PaymentEvent.notification_hash == body.notification_hash)
            app = (await p.session.exec(q)).first()
            if app is not None and app != "simulated":
                need.add("notification_access")
        for kind in sorted(need):
            await cf.require_consent(p.session, shop.id, kind)

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201, guard=consent_now)


def synthetic(body: ManualSaleIn, demo_mode: bool) -> bool:
    """Input nothing was captured for: demo mode, `simulated_upi`, no real UPI app named, no payment reference at
    all, and no client words (tiles, or a server demo line). The client's `typed` flag is never proof (task 24b):
    any `text` needs the microphone consent, and a `notification_hash` or `payment_id` the alerts consent."""
    return (demo_mode and body.payment_source == "simulated_upi" and body.upi_app in (None, "simulated")
            and body.payment_id is None and body.notification_hash is None and body.text is None)


def check_demo_line(body: ManualSaleIn, demo_mode: bool) -> None:
    """A server demo line is accepted only in demo mode, as a Simulated bill with no payment reference."""
    if not demo_mode:
        raise ApiError(422, "demo_only", "Demo lines work only in demo mode")
    if body.demo_line is None or body.demo_line >= len(DEMO_LINES):
        raise ApiError(422, "unknown_demo_line", "Not one of the demo lines")
    if not synthetic(body, demo_mode):
        raise ApiError(422, "demo_line_simulated_only",
                       "A demo line is a Simulated bill with no payment_id or notification_hash")


def new_payment_app(body: ManualSaleIn) -> str:
    """The app recorded for a payment this bill creates. A Simulated bill never records a real app."""
    if body.payment_source == "simulated_upi":
        return "simulated"
    return body.upi_app if body.upi_app not in (None, "simulated") else "phonepe"


def manual_sale_consents(body: ManualSaleIn, demo_mode: bool) -> list[str]:
    """The consents a Manual bill's captured data needs: the microphone for spoken words, the alerts for a payment
    read from a notification. Only genuinely synthetic demo input (see `synthetic`) needs none; a referenced payment
    is also checked for what it really is, under the route lock."""
    if synthetic(body, demo_mode):
        return []
    kinds = []
    if body.text is not None:
        kinds.append("microphone")
    if body.payment_id is not None or body.notification_hash is not None:
        kinds.append("notification_access")
    return kinds


@router.post("/counter/{shop_id}/parse", response_model=ParseOut, operation_id="parse_counter_words",
             responses=responses(401, 403, 404, 422))
async def parse_words(shop_id: uuid.UUID, body: ParseIn, p: Principal = Depends(principal)) -> ParseOut:
    """Manual mode, spoken items: the words become lines (candidates per line) for the owner to check before Save.
    Writes nothing: no counter line, no pool, no transcript. Needs the live microphone consent."""
    shop = await counter_shop(p, shop_id)
    await cf.require_consent(p.session, shop.id, "microphone")
    cat = await cf.load_catalogue(p.session, p.distributor_id)
    await p.session.commit()  # hold no pooled connection while the LLM thinks
    parsed = await cf.parse_text(body.text, cat)
    return ParseOut(lines=[ParsedLineOut(qty=ln.qty, candidates=list(ln.candidates), heard=ln.heard or None)
                           for ln in parsed.lines], parser=parsed.parser)


@router.post("/sales/{sale_id}/answer", response_model=SaleOut, operation_id="answer_sale",
             responses=responses(401, 403, 404, 409, 422))
async def answer_sale(request: Request, sale_id: uuid.UUID, body: SaleAnswer, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> SaleOut:
    """The owner's one tap on a `needs_answer` bill. `kind: pack` → `{line, item_id}`; the checksum runs again
    (saved, another question, or flagged). `kind: confirm` → `{confirm: true}` saves the bill shown;
    `false` flags it; the bill keeps its heard lines for the owner to fix. `kind: split` (two customers, same
    prices) → `{item_id: "basket:<n>"}` picks the n-th basket; a paired payment's bill gets the rest."""
    sale = await p.session.get(Sale, sale_id)
    if sale is None or sale.distributor_id != p.distributor_id:
        raise not_found("sale")
    shop = await counter_shop(p, sale.shop_id)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    cat = await cf.load_catalogue(p.session, p.distributor_id)

    async def mutate(route: Route) -> tuple[SaleOut, list[EventDraft]]:
        s = p.session
        fresh = (await s.exec(select(Sale).where(Sale.id == sale_id).with_for_update()
                              .execution_options(populate_existing=True))).one()
        if fresh.status != "needs_answer" or not fresh.question:
            raise ApiError(409, "not_waiting", "This bill is not waiting for an answer")
        cf.refuse_simulated_off(source=fresh.payment_source)  # a Simulated bill is not settled outside demo mode
        if body.version is not None and body.version != fresh.version:
            raise ApiError(409, "not_waiting", "This bill's question changed; show it again")
        fresh.taps += 1
        q = fresh.question
        lines = [Line(int(x["qty"]), list(x["candidates"]), x.get("heard") or "") for x in q.get("lines", [])]
        paid = fresh.paid_paise
        if q.get("kind") == "split":
            # p69: one tap on a basket. `item_id` is "basket:<n>", the n-th basket shown (left to right).
            raw = (body.item_id or "").removeprefix("basket:")
            if not body.item_id or not body.item_id.startswith("basket:") or not raw.isdigit():
                raise ApiError(422, "answer_invalid", "Pick one of the baskets shown")
            events = await cf.answer_split(s, route, fresh, int(raw), cat)
            events.append(cf.step_event(route, shop.id, "checksum", "question", "owner_tap", "split"))
            return await sale_out(p, fresh), events
        if q.get("kind") == "confirm":
            if body.confirm is None:
                raise ApiError(422, "confirm_required", "Answer this question with confirm: true or false")
            if body.confirm:
                res = checksum.reconcile(lines, paid, catalogue=cat)
            else:
                res = checksum.Result("mismatch", bill=[], heard_total=0, paid=paid,
                                      note="The owner said this is not the bill.")
        else:
            line, item = body.line, body.item_id
            if line is None or item is None or line >= len(lines) or item not in lines[line].candidates:
                raise ApiError(422, "answer_invalid", "Pick one of the options for the line asked")
            # On a cash bill the owner's tap on the pack is also the confirmation of the total.
            lines = checksum.apply_answer(lines, line, item)
            res = checksum.reconcile(lines, paid, catalogue=cat)
        events = await cf.write_bill(s, route, fresh, res, lines, update=True)
        if fresh.status in ("saved", "cash_confirmed"):
            # The bill didn't add up on its own; one tap settled it (drill c): a trace line.
            events.append(cf.step_event(route, shop.id, "checksum", "question", "owner_tap", q.get("kind") or "pack"))
        if fresh.status == "flagged":
            # A flagged bill keeps the lines it was read from (task 36): they are this customer's words, for the
            # owner to fix in Bills, and never join the next customer's bill. A "no" is remembered, so the
            # late-words retry never asks the same question again.
            if q.get("kind") == "confirm" and body.confirm is False:
                fresh.question = {"owner_rejected": True}
                s.add(fresh)
        # A bill first settled by this tap is `sale.saved` (journey c); a "no" that flags it is `sale.updated`
        # (`capture_flow._sale_events`), so the dashboard never shows a flagged bill as the last sale.
        return await sale_out(p, fresh), events

    return await route_write(request, p, shop.route_id, mutate, idem)
