"""The hand-over at a stop (task 26): the driver's count, the owner's tap, and what both do to stock and the route.

- **Count** (`submit_count`): the driver counts each line and ticks the batch and the papers. One `delivery` row per
  move leg, `submitted`; the stop waits for the owner (`awaiting_owner`). Counting again supersedes the last count.
- **Owner** (`confirm` / `refuse`): only the stop's own owner says yes, by a tap on their phone or by reading out the
  code their phone shows (the driver types it). Nothing moves in stock before that (AGENTS.md §5).
- **Stock** moves at the owner's yes: a pick-up leaves the giver's lot and releases its reservation; a drop lands in
  the receiver's lot of the same batch.
- **Short pick-up**: the day is rebuilt so the drop carries what was picked (a live re-plan); none picked cancels
  the move. A short drop is a `discrepancy` for the office. A refusal goes to the failed-stop flow (task c3): both
  owners are asked about the next van, and nothing moves without both yeses.

Each count is a **hand-over** (`handover` row, its id the submission id). Every answer names it: the owner's tap
answers exactly the count their screen showed, and the driver's code reaches only that count. The code's expiry and
its attempts live on that row, so a restart resets nothing; the answer closes it in the same transaction.
Deliveries are also found by **leg** (move id and action): a rebuild copies a stop into a new version with a new id
(task c4), and a recount must still find the count it replaces.
"""
from __future__ import annotations

import hashlib
import hmac
import uuid
from datetime import date, datetime, timedelta
from typing import Any

from sqlalchemy import func, update
from sqlmodel import col, select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.agent import service
from app.agent.service import Ctx, plural
from app.config import get_settings
from app.errors import ApiError
from app.models.tables import Delivery, Document, Handover, Lot, Move, RoutePlan, Shop, Stop
from app.writes import EventDraft, audit


def legs(stop: Stop) -> list[uuid.UUID]:
    return sorted({uuid.UUID(str(i["move_id"])) for i in stop.items if i.get("move_id")})


async def leg_deliveries(s: AsyncSession, move_ids: list[uuid.UUID], action: str,
                         statuses: tuple[str, ...] = ("submitted",), lock: bool = False) -> list[Delivery]:
    q = select(Delivery).where(col(Delivery.move_id).in_(move_ids or [uuid.uuid4()]), Delivery.kind == action,
                               col(Delivery.status).in_(statuses)).order_by(Delivery.move_id)
    if lock:
        q = q.with_for_update().execution_options(populate_existing=True)
    return list((await s.exec(q)).all())


# The code lives 30 minutes; a door takes 5 wrong codes a day, across recounts (a recount must not buy more guesses).
CODE_TTL = timedelta(minutes=30)
CODE_MAX_ATTEMPTS = 5


def owner_code(submission_id: uuid.UUID) -> str:
    """Four digits for one count: the owner reads them out, the driver types them. Made from the submission id, so a
    new count makes a new code. Never stored, never sent to the driver."""
    secret = get_settings().jwt_secret.encode()
    msg = str(submission_id).encode()
    return f"{int.from_bytes(hmac.new(secret, b'stop-code:' + msg, hashlib.sha256).digest()[:4], 'big') % 10_000:04d}"


async def supersede(s: AsyncSession, rows: list[Delivery], now: datetime) -> None:
    """A count that no longer stands (a recount, or the stop failed): its rows and its hand-over close."""
    for d in rows:
        d.status, d.version, d.updated_at = "superseded", d.version + 1, now
        s.add(d)
    ids = {d.submission_id for d in rows if d.submission_id}
    if ids:
        await s.exec(update(Handover).where(col(Handover.id).in_(ids), Handover.status == "open").values(
            status="superseded", version=Handover.version + 1, updated_at=now))


async def door_attempts(s: AsyncSession, h: Handover) -> int:
    """Wrong-or-right code tries at this door on this van day, over every count there."""
    return int((await s.exec(select(func.coalesce(func.sum(Handover.code_attempts), 0)).where(
        Handover.shop_id == h.shop_id, Handover.kind == h.kind, Handover.run_on == h.run_on))).one())


async def open_handover(s: AsyncSession, stop: Stop, rp: RoutePlan, submission_id: uuid.UUID,
                        now: datetime) -> tuple[Handover, list[Delivery]]:
    """The count this answer names, locked, checked against the stop it came through: the same door (shop and action)
    and van day, every one of the stop's lines, and still the stop's current count. A recount, an answered count or
    another door's count is refused, so the app shows the fresh count."""
    h = (await s.exec(select(Handover).where(Handover.id == submission_id).with_for_update()
                      .execution_options(populate_existing=True))).first()
    if h is None or h.distributor_id != stop.distributor_id or h.shop_id != stop.shop_id or h.kind != stop.action \
            or h.run_on != rp.run_on:
        raise ApiError(409, "count_changed", "This count is not the one waiting here", "Load the stop again.")
    if h.status == "superseded":
        raise ApiError(409, "count_changed", "The driver counted again", "Check the new count before you answer.")
    if h.status != "open":
        raise ApiError(409, "not_waiting", "This count was already answered")
    rows = list((await s.exec(select(Delivery).where(Delivery.submission_id == h.id).order_by(Delivery.move_id)
                              .with_for_update().execution_options(populate_existing=True))).all())
    current = await leg_deliveries(s, legs(stop), stop.action, lock=True)
    if not rows or any(d.status != "submitted" for d in rows) or {d.id for d in rows} != {d.id for d in current} \
            or {d.move_id for d in rows} != set(legs(stop)):
        raise ApiError(409, "count_changed", "The driver counted again", "Check the new count before you answer.")
    return h, rows


def close_handover(s: AsyncSession, h: Handover, status: str, now: datetime) -> None:
    h.status, h.version, h.updated_at = status, h.version + 1, now
    s.add(h)


async def leg_stops(s: AsyncSession, route_id: uuid.UUID, run_on: date, move_ids: list[uuid.UUID],
                    action: str) -> tuple[list[Stop], int]:
    """Every stop of this van day, in any version, holding one of these legs; and the latest version number."""
    rows = (await s.exec(select(Stop, RoutePlan.version).join(RoutePlan, RoutePlan.id == Stop.route_plan_id).where(
        RoutePlan.route_id == route_id, RoutePlan.run_on == run_on, Stop.action == action)
        .with_for_update(of=Stop))).all()  # type: ignore[call-overload]
    want = {str(m) for m in move_ids}
    hit = [(st, v) for st, v in rows if any(str(i.get("move_id")) in want for i in st.items)]
    latest = max((v for _, v in hit), default=0)
    return [st for st, _ in hit], latest


async def stop_papers(s: AsyncSession, stop: Stop) -> list[Document]:
    """The drafts that go with this stop: for one of its moves, with the stop's shop on them (as the driver's day)."""
    ids = legs(stop)
    if not ids:
        return []
    docs = (await s.exec(select(Document).where(col(Document.move_id).in_(ids), Document.status != "void")
                         .order_by(Document.number))).all()
    return [d for d in docs if stop.shop_id in (d.shop_id, d.counterparty_shop_id)]


def delivery_payload(stop: Stop, rows: list[Delivery], status: str, plan_version: int,
                     names: dict[str, str]) -> dict[str, Any]:
    """What a delivery event says: this stop's own lines only. No lot ids, no other shop, never the code."""
    return {"stop_id": str(stop.id), "shop_id": str(stop.shop_id), "status": status, "plan_version": plan_version,
            "kind": stop.action,
            "items": [{"move_id": str(d.move_id), "item_id": names.get(str(d.move_id), ""), "qty": d.expected_qty,
                       "counted_qty": d.counted_qty, "kind": d.kind} for d in rows]}


def _event(ctx: Ctx, type_: str, stop: Stop, payload: dict) -> None:
    ctx.drafts.append(EventDraft(type=type_, entity="stop", entity_id=str(stop.id),
                                 audiences=[ctx.route_ch, f"delivery:{ctx.route.id}", f"shop:{stop.shop_id}"],
                                 payload=payload))


def _item_ids(moves: list[Move]) -> dict[str, str]:
    return {str(m.id): m.item_id for m in moves}


async def submit_count(ctx: Ctx, stop: Stop, rp: RoutePlan, counts: dict[uuid.UUID, int],
                       paper_ids: list[uuid.UUID], key: uuid.UUID) -> list[Delivery]:
    s = ctx.session
    ids = legs(stop)
    if set(counts) != set(ids):
        raise ApiError(422, "lines_mismatch", "Count every line on this stop once")
    moves = list((await s.exec(select(Move).where(col(Move.id).in_(ids)).order_by(Move.id).with_for_update()
                               .execution_options(populate_existing=True))).all())
    for m in moves:
        # The c3 rule: a move whose new van day is with its owners, or that rides another day, is not counted here.
        if m.pending_run_on is not None or m.run_on != rp.run_on:
            raise ApiError(422, "move_not_on_this_day", "This item is not on today's van", str(m.id))
        if stop.action == "pick_up" and m.status != "approved":
            raise ApiError(409, "stop_closed", "This pick-up is already done", f"move {m.status}")
        if stop.action == "drop" and m.status != "picked_up":
            raise ApiError(409, "not_picked_up", "Pick this up before the drop", f"move {m.status}")
        expected = m.approved_qty if stop.action == "pick_up" else (m.picked_qty or 0)
        if counts[m.id] > expected:
            raise ApiError(422, "count_too_high", "More than the owners agreed", f"at most {expected}")
    papers = {d.id: d for d in await stop_papers(s, stop)}
    if any(p not in papers for p in paper_ids):
        raise ApiError(422, "unknown_paper", "That paper does not go with this stop")
    # Counting again replaces the last count, and its code with it.
    await supersede(s, await leg_deliveries(s, ids, stop.action, lock=True), ctx.now)
    h = Handover(distributor_id=ctx.route.distributor_id, stop_id=stop.id, shop_id=stop.shop_id, kind=stop.action,
                 run_on=rp.run_on, code_expires_at=ctx.now + CODE_TTL)
    s.add(h)
    await s.flush()
    rows = []
    for m in moves:
        expected = m.approved_qty if stop.action == "pick_up" else (m.picked_qty or 0)
        d = Delivery(distributor_id=ctx.route.distributor_id, stop_id=stop.id, move_id=m.id, kind=stop.action,
                     expected_qty=expected, counted_qty=counts[m.id], route_plan_version=rp.version,
                     status="submitted", idempotency_key=key, submission_id=h.id,
                     paper_ids=[str(p) for p in paper_ids if papers[p].move_id == m.id])
        s.add(d)
        rows.append(d)
    await s.flush()
    for st in (await leg_stops(s, ctx.route.id, rp.run_on, ids, stop.action))[0]:
        if st.status in ("pending", "awaiting_owner"):
            st.status, st.version, st.updated_at = "awaiting_owner", st.version + 1, ctx.now
            s.add(st)
    audit(s, ctx.route.distributor_id, ctx.actor, "stop.counted", "stop", stop.id,
          {"shop_id": str(stop.shop_id), "route_id": str(ctx.route.id), "run_on": rp.run_on, "action": stop.action,
           "lines": [{"move_id": str(d.move_id), "expected": d.expected_qty, "counted": d.counted_qty} for d in rows],
           "papers": [str(p) for p in paper_ids]})
    _event(ctx, "delivery.updated", stop, delivery_payload(stop, rows, "submitted", rp.version, _item_ids(moves)))
    return rows


async def _receiver_lot(ctx: Ctx, m: Move, giver: Lot) -> Lot:
    s = ctx.session
    lot = (await s.exec(select(Lot).where(Lot.shop_id == m.to_shop_id, Lot.batch_id == giver.batch_id)
                        .with_for_update())).first()
    if lot is None:
        lot = Lot(distributor_id=m.distributor_id, shop_id=m.to_shop_id, batch_id=giver.batch_id, qty=0, source="move")
        s.add(lot)
        await s.flush()
    return lot


async def confirm(ctx: Ctx, stop: Stop, rp: RoutePlan, rows: list[Delivery], owner_id: uuid.UUID | None,
                  by_code: bool) -> dict[str, Any]:
    """The owner said yes to the count. Stock moves now; a short pick-up re-plans the day."""
    s = ctx.session
    ids = sorted({d.move_id for d in rows})
    moves = {m.id: m for m in (await s.exec(select(Move).where(col(Move.id).in_(ids)).order_by(Move.id)
                                            .with_for_update().execution_options(populate_existing=True))).all()}
    cycle = await service.trace_cycle(ctx)
    names = await service.item_names(s, ctx.route.distributor_id, {m.item_id for m in moves.values()})
    shop = await ctx.shop_name(stop.shop_id)
    short: list[str] = []
    for d in rows:
        m = moves[d.move_id]
        c = d.counted_qty
        label = names.get(m.item_id, m.item_id)
        # A failed stop elsewhere staged a new van day for this move (task c3): nothing moves until both owners answer.
        if m.pending_run_on is not None or m.run_on != rp.run_on:
            raise ApiError(409, "move_rescheduling", "This item waits for its owners to agree a new van day")
        if d.kind == "pick_up":
            if m.status != "approved":
                raise ApiError(409, "not_waiting", "This count was already answered")
            if c == 0:
                # Nothing to carry: cancelled while still approved, so the reservation, budget and drafts are released.
                await service.cancel_move(ctx, cycle, m, "none_picked", None)
                short.append(f"{shop} gave none of the {m.approved_qty} × {label}, so that move is off.")
            else:
                await s.exec(update(Lot).where(Lot.id == m.lot_id).values(
                    qty=Lot.qty - c, reserved_qty=func.greatest(0, Lot.reserved_qty - m.approved_qty),
                    stock_changed_at=ctx.now, version=Lot.version + 1, updated_at=ctx.now))
                if c < m.approved_qty:
                    # The receiver pays only for what comes: its week's spend drops by the missing units.
                    await s.exec(update(Shop).where(Shop.id == m.to_shop_id).values(
                        spent_this_week_paise=func.greatest(
                            0, Shop.spent_this_week_paise - (m.approved_qty - c) * m.unit_price_paise),
                        version=Shop.version + 1, updated_at=ctx.now))
                    to = await ctx.shop_name(m.to_shop_id)
                    short.append(f"{shop} gave {c} of {m.approved_qty} × {label}. The drop at {to} is now {c}; "
                                 "the drafts keep the agreed count until the accountant revises them.")
                m.picked_qty, m.status = c, "picked_up"
                ctx.event("stock.changed", "lot", m.lot_id, {"shop_id": str(m.from_shop_id),
                                                             "lot_ids": [str(m.lot_id)], "reason": "picked_up"},
                          shops=(m.from_shop_id,))
        else:
            if m.status != "picked_up":
                raise ApiError(409, "not_waiting", "This count was already answered")
            giver = await s.get(Lot, m.lot_id)
            assert giver is not None
            lot = await _receiver_lot(ctx, m, giver)
            lot.qty, lot.stock_changed_at, lot.version, lot.updated_at = lot.qty + c, ctx.now, lot.version + 1, ctx.now
            s.add(lot)
            m.delivered_qty = c
            m.status = "delivered" if c == (m.picked_qty or 0) else "discrepancy"
            if m.status == "discrepancy":
                short.append(f"{shop} took {c} of the {m.picked_qty} × {label} in the van. Flagged for the office.")
            ctx.event("stock.changed", "lot", lot.id, {"shop_id": str(m.to_shop_id), "lot_ids": [str(lot.id)],
                                                       "reason": "delivered"}, shops=(m.to_shop_id,))
        if m.status != "cancelled":
            m.version, m.updated_at = m.version + 1, ctx.now
            s.add(m)
            ctx.event("move.updated", "move", m.id, service.move_payload(m, d.kind), shops=(m.from_shop_id, m.to_shop_id),
                      version=m.version)
        d.status, d.owner_user_id, d.confirmed_at = "confirmed", owner_id, ctx.now
        d.version, d.updated_at = d.version + 1, ctx.now
        s.add(d)
    for st in (await leg_stops(s, ctx.route.id, rp.run_on, ids, stop.action))[0]:
        st.status, st.version, st.updated_at = "done", st.version + 1, ctx.now
        s.add(st)
    audit(s, ctx.route.distributor_id, ctx.actor, "stop.confirmed", "stop", stop.id,
          {"shop_id": str(stop.shop_id), "route_id": str(ctx.route.id), "run_on": rp.run_on, "action": stop.action,
           "by_code": by_code, "short": bool(short),
           "lines": [{"move_id": str(d.move_id), "expected": d.expected_qty, "counted": d.counted_qty} for d in rows]})
    _event(ctx, "stop.confirmed", stop, delivery_payload(stop, rows, "confirmed", rp.version,
                                                          {str(k): v.item_id for k, v in moves.items()}))
    replan = stop.action == "pick_up" and any(d.counted_qty < d.expected_qty for d in rows)
    if cycle is not None:
        how = "read out the code" if by_code else "tapped Confirm"
        msg = f"{shop}'s owner {how} for the {'pick-up' if stop.action == 'pick_up' else 'drop'}: " \
              f"{plural(sum(d.counted_qty for d in rows), 'unit')}."
        ctx.step(cycle, "deliver", " ".join([msg, *short]), None, stop_id=str(stop.id), short=bool(short))
    if replan and rp.run_on >= ctx.today:
        # A live re-plan: the drop carries what was picked, or leaves the list when nothing was.
        await service.rebuild_route_plans(ctx, cycle, {rp.run_on})
    return {"replanned": replan}


async def refuse(ctx: Ctx, stop: Stop, rp: RoutePlan, rows: list[Delivery]) -> dict:
    """The owner said the count is not right. The count is disputed and the stop fails as `owner_refused`: the c3
    flow asks both owners about the next van day; nothing moves before both say yes."""
    s = ctx.session
    ids = sorted({d.move_id for d in rows})
    for d in rows:
        d.status, d.version, d.updated_at = "disputed", d.version + 1, ctx.now
        s.add(d)
    stops, latest = await leg_stops(s, ctx.route.id, rp.run_on, ids, stop.action)
    plans = {p.id: p.version for p in (await s.exec(select(RoutePlan).where(
        col(RoutePlan.id).in_([st.route_plan_id for st in stops])))).all()}
    current = next((st for st in stops if plans.get(st.route_plan_id) == latest), stop)
    for st in stops:
        if st is not current and st.status == "awaiting_owner":
            st.status, st.fail_reason, st.version, st.updated_at = "retry", "owner_refused", st.version + 1, ctx.now
            s.add(st)
    current.status = "pending"  # fail_stop closes a stop that was open; the count it answered is now disputed
    res = await service.fail_stop(ctx, current, "owner_refused")
    items = {str(m.id): m.item_id for m in (await s.exec(select(Move).where(col(Move.id).in_(ids)))).all()}
    _event(ctx, "stop.confirmed", stop, delivery_payload(stop, rows, "disputed", rp.version, items))
    return res
