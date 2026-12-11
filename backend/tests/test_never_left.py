"""ADR-038: an approved move whose van day passed without a pick-up is cancelled by the worker, so its units are at
risk again and the agent can plan them. Goods in the van, or that may be, are never touched."""
from __future__ import annotations

import uuid
from datetime import UTC, date, datetime, timedelta

import pytest
from sqlalchemy import func
from sqlmodel import col, select

from app.agent import service, worker
from app.db import sessionmaker
from app.models.tables import AgentCycle, AuditEvent, Document, Event, Lot, Move, Request, Route, RoutePlan, Shop, Stop
from tests import agent_helpers as h
from tests.demo_ids import ADMIN, DRIVER, ROUTE_ID
from tests.test_delivery_confirm import _answer as owner_answer
from tests.test_delivery_confirm import _count as count_stop
from tests.test_delivery_confirm import _day, _first
from tests.test_failed_stop_approval import _asks, _committed_stop, _fail, _move, _plans, _staged
from twin.store import IST, ist_midnight, load_twin

pytestmark = pytest.mark.db


async def _pin(day: date | None) -> None:
    async with sessionmaker()() as s:
        route = await s.get(Route, ROUTE_ID)
        route.twin_today = day
        s.add(route)
        await s.commit()


async def _row(model, id_):
    async with sessionmaker()() as s:
        row = await s.get(model, id_)
        assert row is not None
        return row


async def _approved() -> list[Move]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(Move).where(Move.status == "approved").order_by(Move.id))).all())


async def _cancels() -> dict[str, dict]:
    async with sessionmaker()() as s:
        rows = (await s.exec(select(AuditEvent).where(AuditEvent.action == "move.cancelled"))).all()
    assert len({a.entity_id for a in rows}) == len(rows), "a move was cancelled twice"
    return {a.entity_id: a.detail for a in rows}


async def _at_risk(lot_id: uuid.UUID) -> int:
    async with sessionmaker()() as s:
        twin = await load_twin(s, ROUTE_ID)
    return next((r["unsold"] for r in twin.at_risk() if r["lot_id"] == str(lot_id)), 0)


async def _sweep(now: datetime | None = None) -> int:
    """The sweep alone, as the worker runs it, without the planning that follows (so the released state shows)."""
    from app.main import app
    now = now or datetime.now(UTC)
    return sum([await worker.system_write(app.state, r, now, service.sweep) for r in await worker.routes_to_sweep(now)])


async def _is_released(m: Move, lot: Lot, shop: Shop, why: str, only_move_to_shop: bool = False) -> None:
    """The move is cancelled, and everything it held is given back once."""
    after = await _move(m.id)
    assert after.status == "cancelled" and after.pending_run_on is None and after.run_on == m.run_on
    async with sessionmaker()() as s:
        same_lot = (await s.exec(select(func.coalesce(func.sum(Move.approved_qty), 0)).where(
            Move.lot_id == m.lot_id, Move.status == "approved"))).one()
        docs = (await s.exec(select(Document).where(Document.move_id == m.id))).all()
        open_asks = (await s.exec(select(Request).where(Request.move_id == m.id, Request.status == "pending"))).all()
    now_lot = await _row(Lot, m.lot_id)
    assert now_lot.qty == lot.qty and now_lot.reserved_qty == same_lot
    spent = (await _row(Shop, m.to_shop_id)).spent_this_week_paise
    back = shop.spent_this_week_paise - m.approved_qty * m.unit_price_paise
    assert spent == back if only_move_to_shop else spent <= back  # given back once, never twice
    assert docs and {d.status for d in docs} == {"void"} and not open_asks
    detail = (await _cancels())[str(m.id)]
    assert detail["why"] == why and detail["run_on"] == m.run_on.isoformat() and detail["qty"] == m.approved_qty


async def _held(m: Move) -> tuple[Lot, Shop]:
    return await _row(Lot, m.lot_id), await _row(Shop, m.to_shop_id)


async def test_a_refused_new_day_is_released_once_the_van_day_is_over(seeded, client, login):
    cid, _, plan, _, body = await _staged(client, login)
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    await h.answer(client, login, (await _asks(m.id))[0], 0)
    lot, shop = await _held(m)
    hidden = await _at_risk(m.lot_id)
    # During the van day itself nothing is cancelled: the van can still come back for it.
    await _pin(plan.run_on)
    await _sweep()
    assert (await _move(m.id)).status == "approved" and not await _cancels()
    await _pin(plan.run_on + timedelta(days=1))
    versions = await _plans(plan.run_on)
    async with sessionmaker()() as s:
        head = (await s.exec(select(func.max(Event.seq)))).one()
    await _sweep()
    await _is_released(m, lot, shop, "new_day_not_agreed", only_move_to_shop=True)
    assert await _at_risk(m.lot_id) >= hidden + m.approved_qty  # the units count as at risk again
    assert "the owners did not agree a new van day" in await h.trace_text(cid)
    # The past day's plan is history: no new version and no route update about it.
    assert await _plans(plan.run_on) == versions
    async with sessionmaker()() as s:
        events = (await s.exec(select(Event).where(Event.seq > head))).all()
    assert not [e for e in events if e.type == "route.updated"]
    assert [e for e in events if e.type == "move.updated" and e.payload["reason"] == "van_day_over"]
    # The dashboard says the move was cancelled, no longer that it stays on its day.
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": plan.run_on.isoformat()},
                          headers=await login(ADMIN))).json()
    assert next(c for c in p["changes"] if c["move_id"] == str(m.id))["state"] == "cancelled"


async def test_an_unanswered_new_day_ends_and_is_released(seeded, client, login):
    _, _, plan, _, body = await _staged(client, login)
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    lot, shop = await _held(m)
    asks = await _asks(m.id)
    # The van day is over, but the owners can still say yes to the new one: not cancelled.
    await _pin(plan.run_on + timedelta(days=1))
    await _sweep()
    waiting = await _move(m.id)
    assert waiting.status == "approved" and waiting.pending_run_on is not None and str(m.id) not in await _cancels()
    # The deadline passes with no answer: the question ends and the same pass releases the units.
    await _sweep(max(r.expires_at for r in asks) + timedelta(minutes=1))
    assert {r.status for r in await _asks(m.id)} <= {"expired", "cancelled"}
    await _is_released(m, lot, shop, "new_day_not_agreed")


async def test_both_yeses_keep_the_move_on_its_new_day(seeded, client, login):
    _, _, plan, _, body = await _staged(client, login)
    mid = uuid.UUID(body["pending_move_ids"][0])
    await _pin(plan.run_on + timedelta(days=1))
    for ask in await _asks(mid):
        await h.answer(client, login, ask, ask.qty)
    await _sweep()
    m = await _move(mid)
    assert m.status == "approved" and m.run_on == date.fromisoformat(body["next_visit_on"])
    assert str(mid) not in await _cancels()


async def test_no_report_at_all_is_released_and_planned_again(seeded, client, login):
    cid, _, plan = await _committed_stop(client, login)
    moves = await _approved()
    assert moves and {m.run_on for m in moves} == {plan.run_on}
    held = {m.id: await _held(m) for m in moves}
    await _pin(plan.run_on + timedelta(days=1))
    assert await _sweep() == len(moves)
    for m in moves:
        await _is_released(m, *held[m.id], "no_pick_up_reported")
    assert "no pick-up was reported" in await h.trace_text(cid)
    async with sessionmaker()() as s:
        c = (await s.exec(select(AgentCycle).where(AgentCycle.route_id == ROUTE_ID)
                          .order_by(col(AgentCycle.created_at).desc()))).first()
    assert c.trigger == "recovery" and c.status == "pending"
    # The agent plans the freed stock and asks its owners again; nothing is approved without their yes.
    await h.run()
    assert (await h.cycle(c.id)).status == "waiting_answers" and await h.pending(c.id) and not await _approved()


async def test_the_sweep_run_twice_changes_nothing_more(seeded, client, login):
    _, _, plan = await _committed_stop(client, login)
    await _pin(plan.run_on + timedelta(days=1))
    assert await _sweep() > 0

    async def state():
        async with sessionmaker()() as s:
            return ((await s.exec(select(func.max(Event.seq)))).one(), (await s.exec(select(func.count()).select_from(
                AuditEvent))).one(), (await s.exec(select(func.count()).select_from(AgentCycle))).one(),
                sorted((str(x.id), x.reserved_qty, x.version) for x in (await s.exec(select(Lot))).all()),
                sorted((str(x.id), x.spent_this_week_paise) for x in (await s.exec(select(Shop))).all()))
    before = await state()
    assert await _sweep() == 0 and await _sweep() == 0
    assert await state() == before
    assert await worker.routes_to_sweep(datetime.now(UTC)) == []  # and the route isn't locked again every two seconds


async def test_goods_in_the_van_are_never_cancelled(seeded, client, login):
    """Picked up with the drop still open, and the drop then refused a new day: the units are in the van."""
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    assert (await count_stop(client, login, plan, stop)).status_code == 200
    assert (await owner_answer(client, login, stop)).status_code == 200
    ids = {i["move_id"] for i in stop["items"]}
    run_on = date.fromisoformat(plan["run_on"])
    await _pin(run_on + timedelta(days=1))
    await _sweep()
    assert {(await _move(uuid.UUID(i))).status for i in ids} == {"picked_up"} and not ids & (await _cancels()).keys()
    async with sessionmaker()() as s:
        rp = (await s.exec(select(RoutePlan).where(RoutePlan.run_on == run_on)
                           .order_by(col(RoutePlan.version).desc()))).first()
        drops = (await s.exec(select(Stop).where(Stop.route_plan_id == rp.id, Stop.action == "drop"))).all()
    drop = next(d for d in drops if ids & {i["move_id"] for i in d.items})
    r = await _fail(client, login, drop)
    assert r.status_code == 200, r.text
    for mid in set(r.json()["pending_move_ids"]) & ids:
        await h.answer(client, login, (await _asks(uuid.UUID(mid)))[0], 0)
    await _sweep()
    assert {(await _move(uuid.UUID(i))).status for i in ids} == {"picked_up"} and not ids & (await _cancels()).keys()


async def test_a_count_waiting_for_the_owner_is_not_cancelled(seeded, client, login):
    """The driver counted at the pick-up and the owner hasn't tapped: the units may be in the van. The late yes works."""
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    assert (await count_stop(client, login, plan, stop)).status_code == 200
    ids = {i["move_id"] for i in stop["items"]}
    await _pin(date.fromisoformat(plan["run_on"]) + timedelta(days=1))
    await _sweep()
    assert {(await _move(uuid.UUID(i))).status for i in ids} == {"approved"} and not ids & (await _cancels()).keys()
    assert (await owner_answer(client, login, stop)).status_code == 200
    assert {(await _move(uuid.UUID(i))).status for i in ids} == {"picked_up"}


async def test_late_reports_after_the_cancel_move_nothing(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    await _pin(date.fromisoformat(plan["run_on"]) + timedelta(days=1))
    await _sweep()
    lot = await _row(Lot, uuid.UUID(stop["items"][0]["lot_id"]))
    assert (await count_stop(client, login, plan, stop)).status_code == 409
    r = await client.post(f"/v1/stops/{stop['id']}/fail", headers=await login(DRIVER), json={"reason": "shop_closed"})
    assert r.status_code == 200 and r.json()["pending_move_ids"] == []
    assert (await _row(Lot, lot.id)).reserved_qty == lot.reserved_qty


async def test_the_real_clock_waits_until_noon_the_next_day(seeded, client, login):
    """Without a pinned day: a count the driver made with no network can still arrive in the morning."""
    await _committed_stop(client, login)
    yesterday = datetime.now(IST).date() - timedelta(days=1)
    async with sessionmaker()() as s:
        for m in (await s.exec(select(Move).where(Move.status == "approved"))).all():
            m.run_on = yesterday
            s.add(m)
        await s.commit()
    await _pin(None)
    midnight = ist_midnight(yesterday + timedelta(days=1))
    n = len(await _approved())
    await _sweep(midnight + timedelta(hours=11, minutes=59))
    assert len(await _approved()) == n and not await _cancels()
    await _sweep(midnight + timedelta(hours=12, minutes=1))
    assert not await _approved() and len(await _cancels()) == n


async def test_freed_while_a_run_is_open_needs_a_new_yes_and_is_planned_after_it(seeded, client, login):
    """The run is still waiting on one owner when a move is cancelled. The holder's old yes is used up (they refused
    the new day), so nothing on that lot is approved without a new answer; and once the run is done, a recovery run
    plans the freed stock (it was reserved when this run planned)."""
    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    hold = next(r for r in reqs if r.kind == "take")
    for r in reqs:
        if r.id != hold.id:
            await h.answer(client, login, r, r.qty)
    await h.run()
    async with sessionmaker()() as s:
        plan = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID)
                             .order_by(col(RoutePlan.version).desc()))).first()
        stop = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "pick_up")
                             .order_by(Stop.seq))).first()
    r = await _fail(client, login, stop)
    assert r.status_code == 200 and r.json()["pending_move_ids"], r.text
    m = await _move(uuid.UUID(r.json()["pending_move_ids"][0]))
    await h.answer(client, login, (await _asks(m.id))[0], 0)
    await _pin(plan.run_on + timedelta(days=1))
    await _sweep()
    assert (await _move(m.id)).status == "cancelled" and (await h.cycle(cid)).status == "waiting_answers"
    async with sessionmaker()() as s:
        before = set((await s.exec(select(Request.id))).all())
    # The last owner says no: the open run plans its next round, then every owner answers.
    await h.answer(client, login, hold, 0)
    await h.run()
    from app.models.tables import Answer
    async with sessionmaker()() as s:
        assumed = (await s.exec(select(Request).where(
            Request.lot_id == m.lot_id, Request.kind == "give", col(Request.id).not_in(before),
            col(Request.status).in_(("accepted", "partial")),
            ~select(Answer.id).where(Answer.request_id == Request.id).exists()))).all()
    assert not assumed, "the holder's refused yes was reused for the freed units"
    await h.answer_all(client, login, cid, lambda q: q.qty)
    assert (await h.cycle(cid)).status == "done"
    async with sessionmaker()() as s:
        later = (await s.exec(select(AgentCycle).where(AgentCycle.route_id == ROUTE_ID, AgentCycle.id != cid,
                                                       AgentCycle.trigger == "recovery"))).all()
    assert later, "no run planned the stock freed while the last run was open"


async def test_a_count_from_the_old_day_does_not_hold_the_move_on_its_new_day(seeded, client, login):
    """Counted at the pick-up, never tapped; the drop failed and both owners moved the move to the next van. That old
    count can't be answered any more, so once the new day is over too, the move is freed."""
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    assert (await count_stop(client, login, plan, stop)).status_code == 200
    mid = stop["items"][0]["move_id"]
    drop = next(s for s in plan["stops"] if s["action"] == "drop" and any(i["move_id"] == mid for i in s["items"]))
    r = await _fail(client, login, Stop(id=uuid.UUID(drop["id"])))
    assert r.status_code == 200 and mid in r.json()["pending_move_ids"], r.text
    for ask in await _asks(uuid.UUID(mid)):
        await h.answer(client, login, ask, ask.qty)
    m = await _move(uuid.UUID(mid))
    assert m.run_on == date.fromisoformat(r.json()["next_visit_on"]) and m.status == "approved"
    await _pin(m.run_on)
    await _sweep()
    assert (await _move(m.id)).status == "approved"  # its new day is today
    await _pin(m.run_on + timedelta(days=1))
    await _sweep()
    assert (await _move(m.id)).status == "cancelled"


async def test_the_real_clock_frees_stock_by_day_only(seeded, client, login):
    """Owners are not asked again in the night: a real route's stock is freed from 8 am."""
    await _committed_stop(client, login)
    today = datetime.now(IST).date()
    async with sessionmaker()() as s:
        for m in (await s.exec(select(Move).where(Move.status == "approved"))).all():
            m.run_on = today - timedelta(days=2)
            s.add(m)
        await s.commit()
    await _pin(None)
    n = len(await _approved())
    await _sweep(ist_midnight(today) + timedelta(minutes=30))
    assert len(await _approved()) == n and not await _cancels()
    await _sweep(ist_midnight(today) + timedelta(hours=8, minutes=1))
    assert not await _approved() and len(await _cancels()) == n
