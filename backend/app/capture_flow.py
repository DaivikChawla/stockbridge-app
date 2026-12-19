"""Counter capture on the database: heard lines, payments, bills (prompt 14, ARCHITECTURE §10 a–d).

Everything here runs inside `route_write` (route lock + route row lock), so lines and payments of one shop are
handled one at a time and two payments can never take the same line.

How a payment finds its bill (docs/reviews/2026-11-27-p14-plan-decision.md):
- Heard lines, not sessions, are what a payment consumes. Lines heard on the server's clock in the last
  `POOL_BEFORE` and not yet on a bill are the pool; the newest `MAX_POOL` count.
- `checksum.reconcile_pool`: the whole pool first; if it only fits after leaving lines out (a TV advert, the
  next customer), the bill waits for the owner's yes. Never saved on a guess.
- A payment that arrives before its words waits `LATE_WINDOW`: the next heard line re-runs the match. A flagged
  bill from such a payment is re-checked the same way. Words that add up later than `QUICK_WINDOW` after the
  payment are a confirm question, never a silent save: by then they may be the next customer's (task 36).
- A payment's pool is bounded by the payments around it (task 36): words heard before the previous payment were
  that customer's, words heard after the next payment are the next customer's.
- A payment never ends with no bill (task 36). Late words that don't add up make a flagged bill at once, and a
  payment that heard nothing at all gets an empty flagged bill when the next payment arrives (`close_expired`).
  A flagged Auto bill holds the lines it was checked against, so they never join the next customer's bill; only
  an exact match by the very next payment takes them back, and then the owner confirms (`reclaim`).

No audio and no transcript is stored: a line keeps only the matched words (`heard`, ≤ 60 characters).
"""
from __future__ import annotations

import asyncio
import hashlib
import logging
import time
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from typing import Any

from sqlmodel import col, func, select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.authz import Principal
from app.config import get_settings
from app.db import bind_tenant, sessionmaker
from app.errors import ApiError
from app.models.base import utcnow
from app.models.tables import (
    Batch,
    CatalogueItem,
    Consent,
    CounterLine,
    CounterSession,
    Lot,
    PaymentEvent,
    Route,
    Sale,
    SaleLine,
    Shop,
)
from app.writes import EventDraft, append_events
from capture import capture, checksum
from capture.capture import Line
from capture.catalogue import Catalogue, from_rows
from speech import llm

log = logging.getLogger("stockbridge.capture")

IDLE_SPLIT = timedelta(seconds=90)    # a quiet counter this long starts a new session
POOL_BEFORE = timedelta(seconds=120)  # lines heard up to this long before a payment can be on its bill
# A payment waits this long for words that arrive after it (task 36: 30 s was too short; a customer who paid, then
# listed the items while the owner bagged them, was 46 s on the S24). Equal to IDLE_SPLIT, so a payment's late words
# always fall in one counter session, and shorter than POOL_BEFORE.
LATE_WINDOW = timedelta(seconds=90)
# Words that add up within this long after the payment close the bill on their own; later ones are a confirm question.
QUICK_WINDOW = timedelta(seconds=30)
EXPIRE_HORIZON = timedelta(hours=24)  # older waiting payments are history: closing them is not this request's job
# A payment row whose phone time is this far behind the server came from an outbox: not a live boundary.
STALE_PAYMENT = timedelta(minutes=2)
CLUSTER_GAP = timedelta(seconds=4)
MAX_POOL = checksum.MAX_POOL


# ---------------------------------------------------------------- inputs


async def load_catalogue(session: AsyncSession, distributor_id: uuid.UUID) -> Catalogue:
    rows = (await session.exec(select(CatalogueItem).where(CatalogueItem.distributor_id == distributor_id,
                                                           CatalogueItem.active))).all()
    return from_rows(rows)


async def consent_live(session: AsyncSession, shop_id: uuid.UUID, kind: str) -> bool:
    return (await session.exec(select(Consent.id).where(Consent.shop_id == shop_id, Consent.kind == kind,
                                                        col(Consent.revoked_at).is_(None)))).first() is not None


async def require_consent(session: AsyncSession, shop_id: uuid.UUID, kind: str) -> None:
    if not await consent_live(session, shop_id, kind):
        raise ApiError(403, "consent_missing", f"The shop has not given {kind.replace('_', ' ')} consent")


@dataclass
class Parsed:
    lines: list[Line]
    parser: str
    fallback: str | None
    parse_ms: int
    removals: list[Line] = field(default_factory=list)


_DEFAULT_PARSE_ANSWERED = capture.parse_answered


async def parse_text(text: str, cat: Catalogue, use_llm: bool = True) -> Parsed:
    """The rule parser's lines, plus any item the LLM (constrained to this catalogue) found that the rules missed
    (`capture.parse_with_removals`). Runs off the event loop. [use_llm] False reads with the rules only (the server's
    own demo lines: fixed words, so the same bill every time)."""
    t0 = time.perf_counter()
    want_llm = use_llm and llm.available()
    if capture.parse_answered is not _DEFAULT_PARSE_ANSWERED:
        lines, parser, answered = await asyncio.to_thread(capture.parse_answered, text, want_llm, cat,
                                                          get_settings().llm_timeout_s)
        removals: list[Line] = []
    else:
        lines, removals, parser, answered = await asyncio.to_thread(capture.parse_with_removals, text, want_llm, cat,
                                                                    get_settings().llm_timeout_s)
    ms = int((time.perf_counter() - t0) * 1000)
    return Parsed(lines, parser, "rules" if want_llm and not answered else None, ms, removals)


# Parses still running, per shop: when each started (its words' heard_at) and an event set when its lines are
# written. One process serves the API (backend/Dockerfile: --workers 1), so memory is enough.
_parsing: dict[uuid.UUID, dict[int, tuple[datetime, asyncio.Event]]] = {}
PARSE_WAIT_MAX = 15.0  # seconds; the wait is the model's timeout plus 2 s, never more than this


class parsing:
    """Marks a shop's words, heard at `started`, as being parsed (the model may take up to LLM_TIMEOUT_S), until
    their lines are written or the parse fails."""

    def __init__(self, shop_id: uuid.UUID, started: datetime) -> None:
        self.shop_id, self.started, self.done = shop_id, started, asyncio.Event()

    async def __aenter__(self) -> None:
        _parsing.setdefault(self.shop_id, {})[id(self)] = (self.started, self.done)

    async def __aexit__(self, *exc: object) -> None:
        running = _parsing.get(self.shop_id, {})
        running.pop(id(self), None)
        if not running:
            _parsing.pop(self.shop_id, None)
        self.done.set()


_payment_order: dict[uuid.UUID, asyncio.Lock] = {}


def payment_order(shop_id: uuid.UUID) -> asyncio.Lock:
    """Held by a payment from before its wait for a parse until it is billed, so two payments that wait on the same
    parse bill in the order they arrived (the earlier one's words are not the later one's)."""
    return _payment_order.setdefault(shop_id, asyncio.Lock())


def parse_running(shop_id: uuid.UUID, before: datetime | None = None) -> bool:
    """Words of this shop heard before `before` (any, when None) are still being parsed."""
    return any(before is None or st <= before for st, _ in _parsing.get(shop_id, {}).values())


async def wait_for_parses(shop_id: uuid.UUID, arrived: datetime) -> float:
    """A payment that arrived while words said before it were still being parsed waits for their lines (at most the
    model's timeout plus 2 s for the write), so it is checked against what was said, not only the rules' early
    lines. Words that started after the payment are not waited for: they are the next customer's. Returns the
    seconds waited."""
    events = [ev for st, ev in _parsing.get(shop_id, {}).values() if st <= arrived]
    if not events:
        return 0.0
    t = time.perf_counter()
    try:
        await asyncio.wait_for(asyncio.gather(*(ev.wait() for ev in events)),
                               min(get_settings().llm_timeout_s + 2.0, PARSE_WAIT_MAX))
    except TimeoutError:
        log.warning("payment stopped waiting for a parse on shop %s", shop_id)
    return time.perf_counter() - t


def notification_hash(app: str, amount_paise: int, ref: str | None, posted_at: datetime) -> str:
    """When the phone sends none: app, amount, the phone's time and the UPI reference if there is one. Never the
    text, so the hash can't be traced back to a payer, and two equal payments a moment apart stay two."""
    return hashlib.sha256(f"{app}|{amount_paise}|{posted_at.isoformat()}|{ref or ''}".encode()).hexdigest()[:40]


# ---------------------------------------------------------------- events


def step_event(route: Route, shop_id: uuid.UUID, stage: str, frm: str, to: str, reason: str) -> EventDraft:
    """A trace line for the dashboard: a capture stage fell back and recovered. No words, no amounts."""
    return EventDraft(type="agent.step", entity="shop", entity_id=str(shop_id), audiences=[f"route:{route.id}"],
                      payload={"step": "fallback", "stage": stage, "from": frm, "to": to, "reason": reason,
                               "shop_id": shop_id})


async def emit_steps(app: Any, distributor_id: uuid.UUID, shop_id: uuid.UUID, drafts_for: Any) -> None:
    """Write trace events outside a REST request (the speech socket), through the same lock and seq path."""
    async with sessionmaker()() as session:
        bind_tenant(session, distributor_id)
        shop = await session.get(Shop, shop_id)
        if shop is None:
            return
        lock = app.state.route_locks.setdefault(shop.route_id, asyncio.Lock())
        await session.commit()
        async with lock:
            route = (await session.exec(select(Route).where(Route.id == shop.route_id).with_for_update()
                                        .execution_options(populate_existing=True))).one()
            events = append_events(session, None, route, drafts_for(route))
            await session.commit()
            await app.state.publish(events)


def _sale_payload(sale: Sale, bill: list[dict]) -> dict:
    qty: dict[str, int] = {}
    for b in bill:
        qty[b["item_id"]] = qty.get(b["item_id"], 0) + b["qty"]
    return {"sale_id": sale.id, "shop_id": sale.shop_id, "day": sale.client_created_at.date().isoformat(),
            "status": sale.status, "total_paise": sale.total_paise, "paid_paise": sale.paid_paise,
            # Flagged bills are a guess for the owner to fix: no item totals for the dashboard until they do.
            "item_qty": [{"item_id": k, "qty": v} for k, v in qty.items()] if sale.status in ("saved", "cash_confirmed")
            else [],
            "question": sale.question if sale.status == "needs_answer" else None}


SETTLED = ("saved", "cash_confirmed")


def _sale_events(route: Route, sale: Sale, bill: list[dict], lot_ids: list[uuid.UUID], update: bool,
                 was: str | None = None) -> list[EventDraft]:
    """`sale.saved` when a bill is first settled; a flagged bill (nothing sold yet) or a change is `sale.updated`, so
    the dashboard's "last sale" line never shows a bill with no items (task 36)."""
    aud = [f"route:{route.id}", f"shop:{sale.shop_id}"]
    if sale.status == "needs_answer":
        types = ["sale.needs_answer"]
        aud = [f"shop:{sale.shop_id}"]
    elif sale.status in SETTLED and not (update and was in SETTLED):
        types = ["sale.saved"]
    else:
        types = ["sale.updated"]
    out = [EventDraft(type=t, entity="sale", entity_id=str(sale.id), entity_version=sale.version, audiences=aud,
                      payload=_sale_payload(sale, bill)) for t in types]
    if lot_ids:
        out.append(EventDraft(type="stock.changed", entity="shop", entity_id=str(sale.shop_id),
                              audiences=[f"route:{route.id}", f"shop:{sale.shop_id}"],
                              payload={"shop_id": sale.shop_id, "lot_ids": lot_ids, "reason": "sale"}))
    return out


# ---------------------------------------------------------------- stock


async def _take_stock(session: AsyncSession, sale: Sale, bill: list[dict]) -> tuple[list[SaleLine], list[uuid.UUID]]:
    """First expiry, first out: each bill line takes from the shop's lots of that item, soonest expiry first.
    Units reserved for a move are not sold. What the lots can't cover is a line with no lot (stock unknown)."""
    lines: list[SaleLine] = []
    touched: list[uuid.UUID] = []
    now = utcnow()
    for b in bill:
        need = b["qty"]
        lots = (await session.exec(
            select(Lot).join(Batch, Batch.id == Lot.batch_id)
            .where(Lot.shop_id == sale.shop_id, Batch.item_id == b["item_id"], Lot.qty > Lot.reserved_qty)
            .order_by(Batch.expiry_on, Lot.id).with_for_update(of=Lot))).all()
        for lot in lots:
            if need == 0:
                break
            take = min(need, lot.qty - lot.reserved_qty)
            lot.qty -= take
            lot.version += 1
            lot.stock_changed_at = lot.updated_at = now
            session.add(lot)
            touched.append(lot.id)
            lines.append(SaleLine(distributor_id=sale.distributor_id, sale_id=sale.id, shop_id=sale.shop_id,
                                  item_id=b["item_id"], qty=take, unit_price_paise=b["price"],
                                  heard=b.get("heard"), lot_id=lot.id))
            need -= take
        if need:
            lines.append(SaleLine(distributor_id=sale.distributor_id, sale_id=sale.id, shop_id=sale.shop_id,
                                  item_id=b["item_id"], qty=need, unit_price_paise=b["price"], heard=b.get("heard")))
    return lines, list(dict.fromkeys(touched))


# ---------------------------------------------------------------- bills


STATUS = {"match": "saved", "cash_confirm": "cash_confirmed", "ask": "needs_answer", "mismatch": "flagged",
          "empty": "flagged"}


def _with_heard(bill: list[dict], lines: list[Line]) -> list[dict]:
    return [{**b, "heard": ln.heard or None} for b, ln in zip(bill, lines)]


async def write_bill(session: AsyncSession, route: Route, sale: Sale, res: checksum.Result, lines: list[Line],
                     *, update: bool = False) -> list[EventDraft]:
    """Set the sale from a checksum result: status, question, bill lines, stock. Returns its events."""
    used = [lines[i] for i in res.used] if res.used is not None else lines
    was = sale.status if update else None
    sale.status = STATUS[res.status]
    sale.checksum_result = res.status
    if sale.status in SETTLED and sale.settled_at is None:
        sale.settled_at = utcnow()  # the 10-minute edit window starts when the bill is first settled
    sale.total_paise = res.heard_total or 0
    sale.question = None
    if sale.status == "needs_answer":
        sale.question = {**(res.question or {}), "lines": [ln.to_dict() for ln in used], "paid": res.paid}
    if update:
        sale.version += 1
        sale.updated_at = utcnow()
        for old in (await session.exec(select(SaleLine).where(SaleLine.sale_id == sale.id))).all():
            await session.delete(old)
    session.add(sale)
    await session.flush()
    bill = _with_heard(res.bill, used) if res.bill and len(res.bill) == len(used) else res.bill
    lot_ids: list[uuid.UUID] = []
    if sale.status in ("saved", "cash_confirmed"):
        sale_lines, lot_ids = await _take_stock(session, sale, bill)
    elif sale.status == "flagged":
        # The nearest reading, for the owner to fix. Stock is not touched until a person decides.
        sale_lines = [SaleLine(distributor_id=sale.distributor_id, sale_id=sale.id, shop_id=sale.shop_id,
                               item_id=b["item_id"], qty=b["qty"], unit_price_paise=b["price"], heard=b.get("heard"))
                      for b in bill]
    else:
        sale_lines = []
    for sl in sale_lines:
        session.add(sl)
    await session.flush()
    return _sale_events(route, sale, bill, lot_ids, update, was)


def new_sale(p: Principal, shop: Shop, *, mode: str, parser: str, paid: int | None, source: str,
             key: uuid.UUID, created: datetime | None = None) -> Sale:
    return Sale(distributor_id=p.distributor_id, shop_id=shop.id, mode=mode, status="flagged", paid_paise=paid,
                total_paise=0, payment_source=source, parser=parser, checksum_result="empty",
                client_created_at=created or utcnow(), idempotency_key=key, created_by_user_id=p.id)


# ---------------------------------------------------------------- the counter pool


async def open_session(session: AsyncSession, shop: Shop, now: datetime) -> CounterSession:
    cur = (await session.exec(select(CounterSession).where(CounterSession.shop_id == shop.id,
                                                           CounterSession.status == "open"))).first()
    if cur is not None and now - cur.last_heard_at <= IDLE_SPLIT:
        return cur
    if cur is not None:
        cur.status, cur.closed_at, cur.updated_at = "expired", now, now
        session.add(cur)
        await session.flush()
    new = CounterSession(distributor_id=shop.distributor_id, shop_id=shop.id, opened_at=now, last_heard_at=now)
    session.add(new)
    await session.flush()
    return new


async def pool(session: AsyncSession, shop_id: uuid.UUID, at: datetime, *, lock: bool = True) -> list[CounterLine]:
    """Lines not on a bill yet, heard in [at − POOL_BEFORE, at + LATE_WINDOW], the newest MAX_POOL, oldest first.
    What the counter shows. A payment's own pool is `payment_pool`. Writers lock them (they run under the route
    lock); reads don't."""
    q = (select(CounterLine).where(
        CounterLine.shop_id == shop_id, col(CounterLine.sale_id).is_(None),
        CounterLine.heard_at >= at - POOL_BEFORE, CounterLine.heard_at <= at + LATE_WINDOW, same_turn(shop_id, at))
        .order_by(col(CounterLine.heard_at).desc(), col(CounterLine.position).desc()).limit(MAX_POOL))
    rows = (await session.exec(q.with_for_update() if lock else q)).all()
    return list(reversed(rows))


def same_turn(shop_id: uuid.UUID, at: datetime) -> Any:
    """A clear between the line and the payment separates the two, even if a flagged bill still holds the line."""
    return ~select(CounterSession.id).where(
        CounterSession.shop_id == shop_id, CounterSession.status == "cleared",
        CounterSession.closed_at >= func.least(CounterLine.heard_at, at),
        CounterSession.closed_at <= func.greatest(CounterLine.heard_at, at),
    ).exists()


def as_lines(rows: list[CounterLine]) -> list[Line]:
    out: list[Line] = []
    gid = 0
    prev: CounterLine | None = None
    for r in rows:
        if prev is not None and r.utterance_id != prev.utterance_id and (r.heard_at - prev.heard_at) > CLUSTER_GAP:
            gid += 1
        out.append(Line(r.qty, list(r.candidates), r.heard or "", source=r.parser, group=f"g{gid}",
                        utterance=r.utterance_id))
        prev = r
    return out


def pool_parser(rows: list[CounterLine]) -> str:
    """The parser label for a bill made from heard lines: "rules" if the rule parser found any of them (the model may
    have added some, each stored as "llm"), otherwise the model's. A bill with no heard lines says "rules"."""
    if not rows:
        return "rules"
    return "rules" if any(r.parser == "rules" for r in rows) else rows[-1].parser


async def consume(session: AsyncSession, rows: list[CounterLine], res: checksum.Result, sale: Sale) -> None:
    """Put the lines this bill uses on it. A flagged bill holds every line it was checked against (task 36): they are
    that customer's words, for the owner to fix, and never join the next customer's bill. Lines the bill held before
    and no longer uses go back to the counter."""
    keep = rows if sale.status == "flagged" else ([rows[i] for i in res.used] if res.used is not None else rows)
    ids = {r.id for r in keep}
    for r in (await session.exec(select(CounterLine).where(CounterLine.sale_id == sale.id))).all():
        if r.id not in ids:
            r.sale_id = None
            session.add(r)
    await put_on_bill(session, keep, sale)


async def put_on_bill(session: AsyncSession, used: list[CounterLine], sale: Sale) -> None:
    """These lines are on this bill, so no later payment sees them; a session with none left is closed."""
    for r in used:
        r.sale_id = sale.id
        session.add(r)
    sess_ids = {r.session_id for r in used}
    await session.flush()
    for sid in sess_ids:
        left = (await session.exec(select(CounterLine.id).where(CounterLine.session_id == sid,
                                                                col(CounterLine.sale_id).is_(None)))).first()
        cs = await session.get(CounterSession, sid)
        if left is None and cs is not None and cs.status == "open":
            cs.status, cs.closed_at, cs.updated_at = "closed", utcnow(), utcnow()
            session.add(cs)


def _boundaries() -> Any:
    """Payment rows that split one customer's words from the next: live ones only. A row whose phone time is well
    behind the server came from an outbox (it would cut a live basket in two), and a stored Simulated alert counts
    only in demo mode."""
    q = select(PaymentEvent.created_at).where(PaymentEvent.created_at - PaymentEvent.posted_at <= STALE_PAYMENT)
    return q if get_settings().demo_mode else q.where(PaymentEvent.upi_app != "simulated")


async def neighbours(session: AsyncSession, pay: PaymentEvent) -> tuple[datetime | None, datetime | None]:
    """When the payments just before and just after this one came in (None if there is none)."""
    base = _boundaries().where(PaymentEvent.shop_id == pay.shop_id, PaymentEvent.id != pay.id)
    prev = (await session.exec(base.where(PaymentEvent.created_at < pay.created_at)
                               .order_by(col(PaymentEvent.created_at).desc()).limit(1))).first()
    nxt = (await session.exec(base.where(PaymentEvent.created_at > pay.created_at)
                              .order_by(col(PaymentEvent.created_at)).limit(1))).first()
    return prev, nxt


async def payment_pool(session: AsyncSession, pay: PaymentEvent, *, sale_id: uuid.UUID | None = None,
                       upto: datetime | None = None) -> list[CounterLine]:
    """The lines a payment's bill may use (task 36): heard from POOL_BEFORE before it, but after the previous payment
    (those were that customer's words), to LATE_WINDOW after it, but before the next payment (those are the next
    customer's). Not on another bill; the lines this payment's own flagged bill holds (`sale_id`) count. The newest
    MAX_POOL, oldest first, locked (writers run under the route lock). `upto`: only lines heard by then (a new
    payment's first check: words that began after it arrived are the next customer's until proven otherwise)."""
    prev, nxt = await neighbours(session, pay)
    free = col(CounterLine.sale_id).is_(None)
    q = select(CounterLine).where(CounterLine.shop_id == pay.shop_id,
                                  free if sale_id is None else (free | (CounterLine.sale_id == sale_id)),
                                  CounterLine.heard_at >= pay.created_at - POOL_BEFORE,
                                  CounterLine.heard_at <= pay.created_at + LATE_WINDOW,
                                  same_turn(pay.shop_id, pay.created_at))
    if prev is not None:
        q = q.where(CounterLine.heard_at > prev)
    if nxt is not None:
        q = q.where(CounterLine.heard_at < nxt)
    if upto is not None:
        q = q.where(CounterLine.heard_at <= upto)
    q = q.order_by(col(CounterLine.heard_at).desc(), col(CounterLine.position).desc()).limit(MAX_POOL)
    return list(reversed((await session.exec(q.with_for_update())).all()))


async def fit(session: AsyncSession, pay: PaymentEvent, cat: Catalogue, *, sale_id: uuid.UUID | None = None,
              upto: datetime | None = None) -> tuple[list[CounterLine], checksum.Result] | None:
    """The checksum for a payment over its pool. None when nothing was heard."""
    rows = await payment_pool(session, pay, sale_id=sale_id, upto=upto)
    if not rows:
        return None
    return rows, checksum.reconcile_pool(as_lines(rows), pay.amount_paise, catalogue=cat)


def as_confirm(res: checksum.Result, note: str) -> checksum.Result:
    """A bill that adds up, shown for the owner's yes instead of saved on its own."""
    return checksum.Result("ask", bill=res.bill, heard_total=res.heard_total, paid=res.paid, used=res.used,
                           question={"kind": "confirm", "line": None, "heard": "", "qty": None, "options": [],
                                     "bill": res.bill, "left_out": []}, note=note)


NOTHING_HEARD = "Nothing was heard for this payment. Add its items."
LATE_NOTE = "These words came a while after the payment. Owner confirms."
RECLAIM_NOTE = "These words were on the last customer's bill, and they add up to this payment. Owner confirms."
LEFTOVER_NOTE = "These earlier unbilled items add up to this payment. Owner confirms."


async def bill_payment(session: AsyncSession, route: Route, sale: Sale, pay: PaymentEvent, rows: list[CounterLine],
                       res: checksum.Result, *, update: bool = False) -> list[EventDraft]:
    sale.parser = pool_parser([rows[i] for i in res.used] if res.used else rows)  # the lines on the bill
    events = await write_bill(session, route, sale, res, as_lines(rows), update=update)
    if sale.status == "needs_answer" and (sale.question or {}).get("kind") == "split":
        sale.question = with_line_ids(sale.question, rows)
        session.add(sale)
    await consume(session, rows, res, sale)
    pay.sale_id = sale.id
    session.add(pay)
    return events


def simulated_off(*, upi_app: str | None = None, source: str | None = None) -> bool:
    """A Simulated payment or bill outside demo mode: it never settles anything (task 24c). Stored ones made while
    demo mode was on stay as they are; nothing matches them, attaches them or answers them."""
    return not get_settings().demo_mode and (upi_app == "simulated" or source == "simulated_upi")


def refuse_simulated_off(*, upi_app: str | None = None, source: str | None = None) -> None:
    if simulated_off(upi_app=upi_app, source=source):
        raise ApiError(422, "demo_only", "Simulated payments work only in demo mode")


def payment_sale(p: Principal, shop: Shop, pay: PaymentEvent) -> Sale:
    return new_sale(p, shop, mode="auto", parser="rules", paid=pay.amount_paise,
                    source="simulated_upi" if pay.upi_app == "simulated" else "upi",
                    key=uuid.uuid5(uuid.NAMESPACE_URL, f"payment:{pay.id}"))


def open_flag(sale: Sale | None) -> bool:
    """An Auto bill that didn't add up and nobody has touched: late words may still close it, and Manual may take its
    payment over. Once the owner edited it or said no, it is theirs."""
    q = (sale.question or {}) if sale is not None else {}
    return (sale is not None and sale.status == "flagged" and sale.mode == "auto"
            and not q.get("owner_rejected") and not q.get("owner_edited"))


def manual_may_take(sale: Sale | None) -> bool:
    """A payment's Auto bill that a Manual bill for the same payment may replace: an open flagged bill, or a question
    nobody has answered yet (the phone hands the payment to Manual at 30 s; late words may have asked meanwhile)."""
    return open_flag(sale) or (sale is not None and sale.mode == "auto" and sale.status == "needs_answer"
                               and sale.taps == 0)


class _Usable:
    """Which stored payments may still be billed: the consent and Simulated rules of tasks 24b and 24c."""

    def __init__(self, session: AsyncSession, shop_id: uuid.UUID) -> None:
        self.session, self.shop_id, self.alerts = session, shop_id, None

    async def __call__(self, pay: PaymentEvent) -> bool:
        if simulated_off(upi_app=pay.upi_app):
            return False  # a stored Simulated alert closes nothing once demo mode is off (task 24c)
        if pay.upi_app != "simulated":  # a real alert is used only while the alerts consent is live (task 24b)
            if self.alerts is None:
                self.alerts = await consent_live(self.session, self.shop_id, "notification_access")
            return self.alerts
        return True


async def retry_waiting_payments(p: Principal, shop: Shop, route: Route, cat: Catalogue, now: datetime,
                                 new_ids: set[uuid.UUID] | None = None) -> tuple[list[EventDraft], Sale | None]:
    """Lines just arrived (`new_ids`, heard at `now`): a payment of the last LATE_WINDOW whose pool they joined, with
    no bill or an open flagged Auto bill, tries again, oldest first.
    - The words add up: the bill closes (saved, or one question). Later than QUICK_WINDOW after the payment, a match
      is a confirm question instead: by then the words may be the next customer's.
    - They don't, and the payment had no bill: a flagged bill now, holding these lines, so the owner sees the payment
      at once (task 36: a payment never ends with no bill). An existing flagged bill only changes when words add up.
    """
    session = p.session
    pays = (await session.exec(select(PaymentEvent).where(PaymentEvent.shop_id == shop.id,
                                                          PaymentEvent.created_at >= now - LATE_WINDOW)
                               .order_by(PaymentEvent.created_at))).all()
    # A payment that came in after the words (it was saved while they were being parsed) tries first: words before
    # a payment are its customer's, as everywhere else. Then the waiting ones, oldest first.
    pays = sorted(pays, key=lambda pay: (pay.created_at <= now, pay.created_at))
    usable = _Usable(session, shop.id)
    for pay in pays:
        if not await usable(pay):
            continue
        sale = await session.get(Sale, pay.sale_id) if pay.sale_id else None
        if sale is not None and not open_flag(sale):
            continue
        got = await fit(session, pay, cat, sale_id=sale.id if sale is not None else None)
        if got is None or (new_ids is not None and not any(r.id in new_ids for r in got[0])):
            continue
        rows, res = got
        if res.status == "match" and now - pay.created_at > QUICK_WINDOW:
            res = as_confirm(res, LATE_NOTE)
        if res.status not in ("match", "ask") and sale is not None:
            continue
        update = sale is not None
        if sale is None:
            sale = payment_sale(p, shop, pay)
        events = await bill_payment(session, route, sale, pay, rows, res, update=update)
        return events, sale
    return [], None


async def close_expired(p: Principal, shop: Shop, route: Route, cat: Catalogue, now: datetime) -> list[EventDraft]:
    """Payments of this shop still with no bill after their late window get a flagged bill (task 36): the money came
    in, so the owner sees it in Bills and fixes it with tiles. Runs when the next payment arrives, under the route
    lock, before that payment's pool is read, and on every heard line. The owner's Manual save for such a payment
    takes the flagged bill over, so the two never race."""
    session = p.session
    pays = (await session.exec(select(PaymentEvent).where(
        PaymentEvent.shop_id == shop.id, col(PaymentEvent.sale_id).is_(None),
        PaymentEvent.created_at < now - LATE_WINDOW, PaymentEvent.created_at >= now - EXPIRE_HORIZON)
        .order_by(PaymentEvent.created_at))).all()
    usable = _Usable(session, shop.id)
    mic = None
    events: list[EventDraft] = []
    for pay in pays:
        if not await usable(pay):
            continue
        if mic is None:
            mic = await consent_live(session, shop.id, "microphone")
        got = await fit(session, pay, cat) if mic else None
        rows, res = got if got is not None else ([], checksum.Result("empty", paid=pay.amount_paise, note=NOTHING_HEARD))
        if res.status == "match":
            res = as_confirm(res, LATE_NOTE)
        events += await bill_payment(session, route, payment_sale(p, shop, pay), pay, rows, res)
    return events


async def bill_new_payment(p: Principal, shop: Shop, route: Route, pay: PaymentEvent, cat: Catalogue
                           ) -> tuple[Sale | None, list[EventDraft]]:
    """A payment just came in: its bill from its pool, or None (nothing heard, it waits for late words).

    Its own pool first. If that doesn't fit (or is empty), and the payment just before has an open flagged bill, the
    lines that bill holds are tried with it: an exact match means they were this customer's (the earlier payment was
    someone else's, or the words came after it), so they move here as a confirm question, never a silent save, and
    the earlier bill is read again without them.
    """
    session = p.session
    got = await fit(session, pay, cat, upto=pay.created_at)
    if got is not None and got[1].status in ("match", "ask"):
        sale = payment_sale(p, shop, pay)
        return sale, await bill_payment(session, route, sale, pay, *got)
    paired = await pair_split(p, shop, route, pay, cat, got[0] if got is not None else [])
    if paired is not None:
        return paired
    back = await reclaim(session, pay, cat, got[0] if got is not None else [])
    if back is None:
        leftover = await reclaim_unbilled(session, pay, cat, got[0] if got is not None else [])
        if leftover is not None:
            lrows, lres = leftover
            sale = payment_sale(p, shop, pay)
            return sale, await bill_payment(session, route, sale, pay, lrows, lres)
        if got is None:
            return None, []
        sale = payment_sale(p, shop, pay)
        return sale, await bill_payment(session, route, sale, pay, *got)
    rows, res, earlier, earlier_pay = back
    sale = payment_sale(p, shop, pay)
    events = await bill_payment(session, route, sale, pay, rows, res)
    left = list((await session.exec(select(CounterLine).where(CounterLine.sale_id == earlier.id)
                                    .order_by(CounterLine.heard_at, CounterLine.position))).all())
    again = (checksum.reconcile_pool(as_lines(left), earlier_pay.amount_paise, catalogue=cat) if left
             else checksum.Result("empty", paid=earlier_pay.amount_paise, note=NOTHING_HEARD))
    if again.status == "match":
        again = as_confirm(again, LATE_NOTE)
    events += await bill_payment(session, route, earlier, earlier_pay, left, again, update=True)
    return sale, events


async def reclaim(session: AsyncSession, pay: PaymentEvent, cat: Catalogue, own: list[CounterLine]
                  ) -> tuple[list[CounterLine], checksum.Result, Sale, PaymentEvent] | None:
    """The previous payment's open flagged bill's lines (heard in this payment's POOL_BEFORE) plus this payment's own
    lines, if together they add up exactly."""
    prev = (await session.exec(select(PaymentEvent).where(
        PaymentEvent.shop_id == pay.shop_id, PaymentEvent.id != pay.id, PaymentEvent.created_at < pay.created_at,
        PaymentEvent.created_at - PaymentEvent.posted_at <= STALE_PAYMENT)
        .order_by(col(PaymentEvent.created_at).desc()).limit(1))).first()
    earlier = await session.get(Sale, prev.sale_id) if prev is not None and prev.sale_id else None
    if prev is None or earlier is None or not open_flag(earlier) or simulated_off(upi_app=prev.upi_app):
        return None
    held = list((await session.exec(select(CounterLine).where(
        CounterLine.sale_id == earlier.id, CounterLine.heard_at >= pay.created_at - POOL_BEFORE,
        same_turn(pay.shop_id, pay.created_at))
        .with_for_update())).all())
    if not held:
        return None
    rows = sorted([*held, *own], key=lambda r: (r.heard_at, r.position))[-MAX_POOL:]
    res = checksum.reconcile_pool(as_lines(rows), pay.amount_paise, catalogue=cat)
    if res.status != "match":
        return None
    return rows, as_confirm(res, RECLAIM_NOTE), earlier, prev


async def reclaim_unbilled(session: AsyncSession, pay: PaymentEvent, cat: Catalogue, own: list[CounterLine]
                           ) -> tuple[list[CounterLine], checksum.Result] | None:
    """Earlier unbilled (`sale_id` is None) counter lines from before the previous payment (when two customers spoke
    before paying and paid out of order), combined with this payment's own lines if they fit cleanly as one confirm."""
    prev, _ = await neighbours(session, pay)
    if prev is None:
        return None
    leftover = list((await session.exec(select(CounterLine).where(
        CounterLine.shop_id == pay.shop_id, col(CounterLine.sale_id).is_(None),
        CounterLine.heard_at >= pay.created_at - POOL_BEFORE, CounterLine.heard_at <= prev,
        same_turn(pay.shop_id, pay.created_at))
        .order_by(col(CounterLine.heard_at).desc(), col(CounterLine.position).desc())
        .limit(MAX_POOL).with_for_update())).all())
    if not leftover:
        return None
    rows = sorted([*leftover, *own], key=lambda r: (r.heard_at, r.position))[-MAX_POOL:]
    res = checksum.reconcile_pool(as_lines(rows), pay.amount_paise, catalogue=cat)
    if res.status == "match":
        return rows, as_confirm(res, LEFTOVER_NOTE)
    if res.status == "ask" and (res.question or {}).get("kind") == "confirm":
        leftover_ids = {r.id for r in leftover}
        used_rows = [rows[i] for i in res.used] if res.used is not None else rows
        if any(r.id in leftover_ids for r in used_rows):
            return rows, res
    return None


def log_latency(kind: str, shop_id: uuid.UUID, timings: dict[str, int]) -> None:
    """One structured line per stage set. Never words or amounts."""
    log.info("capture.latency %s shop=%s %s", kind, shop_id, " ".join(f"{k}={v}" for k, v in timings.items()))


# ---------------------------------------------------------------- p69: two customers, same prices, two payments

SPLIT_PAIR_NOTE = ("Two customers asked for items with the same prices. Tap the basket this customer took; the "
                   "other payment's bill is the rest.")
PAIR_ONE_NOTE = ("Only one way to share these items between the two payments adds up for both. Owner confirms.")
PAIR_SAVED_NOTE = "The owner picked the other customer's basket; these are the items left, and they add up exactly."


def with_line_ids(question: dict, rows: list[CounterLine]) -> dict:
    """A split question's baskets name their counter lines by id, so a tap moves exactly those lines."""
    baskets = [{**b, "line_ids": [str(rows[i].id) for i in b["used"]]} for b in question.get("baskets", [])]
    return {**question, "baskets": baskets, "line_ids": [str(r.id) for r in rows]}


def waiting_split(sale: Sale | None) -> bool:
    """An Auto bill showing baskets that nobody has tapped yet."""
    q = (sale.question or {}) if sale is not None else {}
    return (sale is not None and sale.mode == "auto" and sale.status == "needs_answer" and sale.taps == 0
            and q.get("kind") == "split")


async def rows_by_id(session: AsyncSession, ids: list[str]) -> list[CounterLine]:
    want = [uuid.UUID(i) for i in ids]
    got = {r.id: r for r in (await session.exec(select(CounterLine).where(col(CounterLine.id).in_(want))
                                                .with_for_update())).all()}
    return [got[i] for i in want if i in got]


def pinned(rows: list[CounterLine], packs: list[str]) -> list[Line]:
    """These lines with the packs the basket chose."""
    return [Line(r.qty, [pk], r.heard or "", source=r.parser) for r, pk in zip(rows, packs)]


async def pair_split(p: Principal, shop: Shop, route: Route, pay: PaymentEvent, cat: Catalogue,
                     own: list[CounterLine]) -> tuple[Sale, list[EventDraft]] | None:
    """The payment just before showed baskets (several ways to read it from the same-price items heard), and this
    payment's own words don't fit. If what the other baskets leave, with this payment's own lines, adds up exactly to
    this payment, the two customers shared those items: this payment shows the matching baskets too, and one tap on
    either bill settles both. When only one way works for both amounts, each bill is a yes/no instead. Never a
    silent pick."""
    session = p.session
    prev = (await session.exec(select(PaymentEvent).where(
        PaymentEvent.shop_id == pay.shop_id, PaymentEvent.id != pay.id, PaymentEvent.created_at < pay.created_at,
        PaymentEvent.created_at - PaymentEvent.posted_at <= STALE_PAYMENT)
        .order_by(col(PaymentEvent.created_at).desc()).limit(1))).first()
    earlier = await session.get(Sale, prev.sale_id) if prev is not None and prev.sale_id else None
    if prev is None or earlier is None or not waiting_split(earlier) or simulated_off(upi_app=prev.upi_app):
        return None
    q = earlier.question or {}
    held = await rows_by_id(session, q.get("line_ids", []))
    if not held or len(held) != len(q.get("line_ids", [])):
        return None
    ways: list[tuple[int, dict, list[CounterLine], checksum.Result]] = []
    for k, b in enumerate(q.get("baskets", [])):
        taken = set(b.get("line_ids", []))
        rest = sorted([r for r in held if str(r.id) not in taken] + own, key=lambda r: (r.heard_at, r.position))
        if not rest:
            continue
        res = checksum.reconcile(as_lines(rest), pay.amount_paise, catalogue=cat)
        if res.status == "match":
            ways.append((k, b, rest, res))
    if not ways:
        return None
    sale = payment_sale(p, shop, pay)
    if len(ways) == 1:
        k, b, rest, res = ways[0]
        idx = [i for i, r in enumerate(held) if str(r.id) in set(b["line_ids"])]
        first = checksum.reconcile([pinned([held[i]], [pk])[0] for i, pk in zip(idx, b["packs"])],
                                   earlier.paid_paise, catalogue=cat)
        first = checksum.Result("ask", bill=first.bill, heard_total=first.heard_total, paid=first.paid, used=idx,
                                question={"kind": "confirm", "line": None, "heard": "", "qty": None, "options": [],
                                          "bill": first.bill, "left_out": b.get("left_out", [])},
                                note=PAIR_ONE_NOTE)
        events = await bill_payment(session, route, earlier, prev, held, first, update=True)
        events += await bill_payment(session, route, sale, pay, rest, as_confirm(res, PAIR_ONE_NOTE))
        return sale, events
    # Several ways: both bills show the same choice; this bill's baskets are what each of the other's leaves.
    keep = [k for k, *_ in ways]
    narrowed = {**q, "baskets": [q["baskets"][k] for k in keep], "pair": str(sale.id)}
    baskets = []
    for _, _, rest, res in ways:
        baskets.append({"used": list(range(len(rest))), "packs": [ln["item_id"] for ln in res.bill],
                        "bill": res.bill, "left_out": [], "line_ids": [str(r.id) for r in rest]})
    mine = checksum.Result("ask", bill=[], heard_total=pay.amount_paise, paid=pay.amount_paise, used=None,
                           question={"kind": "split", "line": None, "heard": "", "qty": None, "options": [],
                                     "baskets": baskets}, note=SPLIT_PAIR_NOTE)
    events = await write_bill(session, route, sale, mine, as_lines(own), update=False)
    sale.question = {**(sale.question or {}), "baskets": baskets, "pair": str(earlier.id),
                     "line_ids": sorted({i for b in baskets for i in b["line_ids"]})}
    session.add(sale)
    await consume(session, own, mine, sale)
    pay.sale_id = sale.id
    session.add(pay)
    earlier.question = narrowed
    earlier.version += 1
    earlier.updated_at = utcnow()
    session.add(earlier)
    await session.flush()
    # The first bill's baskets changed (fewer, and now paired): its phone shows the new ones and the new version, so a
    # tap never answers the old list.
    events += _sale_events(route, earlier, [], [], True, earlier.status)
    return sale, events


async def answer_split(session: AsyncSession, route: Route, sale: Sale, basket: int, cat: Catalogue
                       ) -> list[EventDraft]:
    """The owner tapped basket `basket` on a split question: this bill is that basket's lines with its packs; lines
    it held and didn't use go back to the counter. A paired bill (the other customer's payment) gets the rest, which
    add up exactly, so the same tap settles it."""
    q = sale.question or {}
    baskets = q.get("baskets", [])
    if not 0 <= basket < len(baskets):
        raise ApiError(422, "answer_invalid", "Pick one of the baskets shown")
    b = baskets[basket]
    rows = await rows_by_id(session, b["line_ids"])
    if len(rows) != len(b["line_ids"]):
        raise ApiError(409, "not_waiting", "These items changed; show the bill again")
    lines = pinned(rows, b["packs"])
    res = checksum.reconcile(lines, sale.paid_paise, catalogue=cat)
    pair_id = q.get("pair")
    events = await write_bill(session, route, sale, res, lines, update=True)
    for r in (await session.exec(select(CounterLine).where(CounterLine.sale_id == sale.id))).all():
        if r.id not in {x.id for x in rows}:
            r.sale_id = None
            session.add(r)
    await put_on_bill(session, rows, sale)
    if pair_id:
        other = await session.get(Sale, uuid.UUID(pair_id))
        if other is not None and waiting_split(other):
            obs = (other.question or {}).get("baskets", [])
            ob = obs[basket] if basket < len(obs) else None  # the two bills list their baskets in the same order
            if ob is not None and set(ob["line_ids"]).isdisjoint(b["line_ids"]):
                orows = await rows_by_id(session, ob["line_ids"])
                olines = pinned(orows, ob["packs"])
                ores = checksum.reconcile(olines, other.paid_paise, catalogue=cat)
                if ores.status == "match":
                    ores = checksum.Result("match", bill=ores.bill, heard_total=ores.heard_total, paid=ores.paid,
                                           note=PAIR_SAVED_NOTE)
                events += await write_bill(session, route, other, ores, olines, update=True)
                for r in (await session.exec(select(CounterLine).where(CounterLine.sale_id == other.id))).all():
                    if r.id not in {x.id for x in orows}:
                        r.sale_id = None
                        session.add(r)
                await put_on_bill(session, orows, other)
    return events
