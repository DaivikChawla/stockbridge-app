"""Counter capture on the database: heard lines, payments, bills (prompt 14, ARCHITECTURE §10 a–d).

Everything here runs inside `route_write` (route lock + route row lock), so lines and payments of one shop are
handled one at a time and two payments can never take the same line.

How a payment finds its bill (docs/reviews/2026-11-27-p14-plan-decision.md):
- Heard lines, not sessions, are what a payment consumes. Lines heard on the server's clock in the last
  `POOL_BEFORE` and not yet on a bill are the pool; the newest `MAX_POOL` count.
- `checksum.reconcile_pool`: the whole pool first; if it only fits after leaving lines out (a TV advert, the
  next customer), the bill waits for the owner's yes. Never saved on a guess.
- A payment that arrives before its words waits `LATE_WINDOW`: the next heard line re-runs the match. A flagged
  bill from such a payment is re-checked the same way.

No audio and no transcript is stored: a line keeps only the matched words (`heard`, ≤ 60 characters).
"""
from __future__ import annotations

import asyncio
import hashlib
import logging
import time
import uuid
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Any

from sqlmodel import col, select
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
LATE_WINDOW = timedelta(seconds=30)   # a payment waits this long for words that arrive after it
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


async def parse_text(text: str, cat: Catalogue, use_llm: bool = True) -> Parsed:
    """The rule parser's lines, plus any item the LLM (constrained to this catalogue) found that the rules missed
    (`capture.parse_answered`). Runs off the event loop. [use_llm] False reads with the rules only (the server's own demo lines: fixed words, so the same bill every time)."""
    t0 = time.perf_counter()
    want_llm = use_llm and llm.available()
    lines, parser, answered = await asyncio.to_thread(capture.parse_answered, text, want_llm, cat,
                                                      get_settings().llm_timeout_s)
    ms = int((time.perf_counter() - t0) * 1000)
    return Parsed(lines, parser, "rules" if want_llm and not answered else None, ms)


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


def _sale_events(route: Route, sale: Sale, bill: list[dict], lot_ids: list[uuid.UUID], update: bool) -> list[EventDraft]:
    aud = [f"route:{route.id}", f"shop:{sale.shop_id}"]
    if sale.status == "needs_answer":
        types = ["sale.needs_answer"]
        aud = [f"shop:{sale.shop_id}"]
    else:
        types = ["sale.updated" if update else "sale.saved"]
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
    sale.status = STATUS[res.status]
    sale.checksum_result = res.status
    if sale.status in ("saved", "cash_confirmed") and sale.settled_at is None:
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
    return _sale_events(route, sale, bill, lot_ids, update)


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
    Writers lock them (they run under the route lock); reads don't."""
    q = (select(CounterLine).where(
        CounterLine.shop_id == shop_id, col(CounterLine.sale_id).is_(None),
        CounterLine.heard_at >= at - POOL_BEFORE, CounterLine.heard_at <= at + LATE_WINDOW)
        .order_by(col(CounterLine.heard_at).desc(), col(CounterLine.position).desc()).limit(MAX_POOL))
    rows = (await session.exec(q.with_for_update() if lock else q)).all()
    return list(reversed(rows))


def as_lines(rows: list[CounterLine]) -> list[Line]:
    return [Line(r.qty, list(r.candidates), r.heard or "", source=r.parser) for r in rows]


def pool_parser(rows: list[CounterLine]) -> str:
    """The parser label for a bill made from heard lines: "rules" if the rule parser found any of them (the model may
    have added some, each stored as "llm"), otherwise the model's."""
    return "rules" if any(r.parser == "rules" for r in rows) else rows[-1].parser


async def consume(session: AsyncSession, rows: list[CounterLine], res: checksum.Result, sale: Sale) -> None:
    """Put the lines this bill uses on it. A flagged bill takes none: they stay for the next payment."""
    if sale.status == "flagged":
        return
    await put_on_bill(session, [rows[i] for i in res.used] if res.used is not None else rows, sale)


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


async def fit(session: AsyncSession, pay: PaymentEvent, cat: Catalogue
              ) -> tuple[list[CounterLine], checksum.Result] | None:
    """The checksum for a payment over the pool. None when nothing was heard."""
    rows = await pool(session, pay.shop_id, pay.created_at)
    if not rows:
        return None
    return rows, checksum.reconcile_pool(as_lines(rows), pay.amount_paise, catalogue=cat)


async def bill_payment(session: AsyncSession, route: Route, sale: Sale, pay: PaymentEvent, rows: list[CounterLine],
                       res: checksum.Result, *, update: bool = False) -> list[EventDraft]:
    sale.parser = pool_parser([rows[i] for i in res.used] if res.used else rows)  # the lines on the bill
    events = await write_bill(session, route, sale, res, as_lines(rows), update=update)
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


async def retry_waiting_payments(p: Principal, shop: Shop, route: Route, cat: Catalogue,
                                 now: datetime) -> tuple[list[EventDraft], Sale | None]:
    """A line just arrived: a payment of the last LATE_WINDOW with no bill, or with a flagged Auto bill, tries
    again. Only a fit (match or one question) changes anything; otherwise it keeps waiting."""
    session = p.session
    pays = (await session.exec(select(PaymentEvent).where(PaymentEvent.shop_id == shop.id,
                                                          PaymentEvent.created_at >= now - LATE_WINDOW)
                               .order_by(PaymentEvent.created_at))).all()
    alerts = None
    for pay in pays:
        if simulated_off(upi_app=pay.upi_app):
            continue  # a stored Simulated alert closes nothing once demo mode is off (task 24c)
        if pay.upi_app != "simulated":  # a real alert is used only while the alerts consent is live (task 24b)
            if alerts is None:
                alerts = await consent_live(session, shop.id, "notification_access")
            if not alerts:
                continue
        sale = await session.get(Sale, pay.sale_id) if pay.sale_id else None
        q = (sale.question or {}) if sale is not None else {}
        if sale is not None and not (sale.status == "flagged" and sale.mode == "auto"
                                     and not q.get("owner_rejected") and not q.get("owner_edited")):
            continue
        got = await fit(session, pay, cat)
        if got is None or got[1].status not in ("match", "ask"):
            continue
        update = sale is not None
        if sale is None:
            sale = payment_sale(p, shop, pay)
        events = await bill_payment(session, route, sale, pay, *got, update=update)
        return events, sale
    return [], None


def log_latency(kind: str, shop_id: uuid.UUID, timings: dict[str, int]) -> None:
    """One structured line per stage set. Never words or amounts."""
    log.info("capture.latency %s shop=%s %s", kind, shop_id, " ".join(f"{k}={v}" for k, v in timings.items()))
