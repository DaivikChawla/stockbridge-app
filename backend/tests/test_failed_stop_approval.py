"""Task c3: a failed stop records at once, but the new van day waits for both owners' yes (AGENTS.md §5)."""
from __future__ import annotations

import uuid
from datetime import date, timedelta

import pytest
from sqlalchemy import func
from sqlmodel import col, select

from app.db import sessionmaker
from app.models.tables import AuditEvent, Move, Request, RoutePlan, Stop
from tests import agent_helpers as h
from tests.demo_ids import ADMIN, DRIVER, ROUTE_ID

pytestmark = pytest.mark.db


async def _committed_stop(client, login) -> tuple[uuid.UUID, Stop, RoutePlan]:
    """Run a cycle with every owner saying yes; return a pick-up stop whose moves can still move to the next van."""
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)
    async with sessionmaker()() as s:
        plan = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID)
                             .order_by(col(RoutePlan.version).desc()))).first()
        assert plan is not None
        stops = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "pick_up")
                              .order_by(Stop.seq))).all()
        assert stops
        return cid, stops[0], plan


async def _fail(client, login, stop: Stop, key: str | None = None):
    headers = {**await login(DRIVER), **({"Idempotency-Key": key} if key else {})}
    return await client.post(f"/v1/stops/{stop.id}/fail", headers=headers, json={"reason": "shop_closed"})


async def _plans(route_day: date | None = None) -> int:
    async with sessionmaker()() as s:
        q = select(func.count()).select_from(RoutePlan).where(RoutePlan.route_id == ROUTE_ID)
        if route_day:
            q = q.where(RoutePlan.run_on == route_day)
        return (await s.exec(q)).one()


async def _asks(move_id: uuid.UUID) -> list[Request]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(Request).where(Request.move_id == move_id, Request.kind == "reschedule")
                                  .order_by(Request.id))).all())


async def _move(move_id: uuid.UUID) -> Move:
    async with sessionmaker()() as s:
        m = await s.get(Move, move_id)
        assert m is not None
        return m


async def _staged(client, login):
    cid, stop, plan = await _committed_stop(client, login)
    before = await _plans()
    r = await _fail(client, login, stop)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["awaiting_owners"] and body["pending_move_ids"], body
    return cid, stop, plan, before, body


async def test_failure_is_recorded_at_once_and_the_route_stays(seeded, client, login):
    cid, stop, plan, before, body = await _staged(client, login)
    new_day = date.fromisoformat(body["next_visit_on"])
    assert body["rescheduled_move_ids"] == [] and body["status"] == "retry"
    # Recorded at once: the stop, the audit row the dashboard's Exceptions read, and the day book.
    async with sessionmaker()() as s:
        assert (await s.get(Stop, stop.id)).status == "retry"
        a = (await s.exec(select(AuditEvent).where(AuditEvent.action == "stop.failed"))).one()
    assert a.detail["shop_id"] == str(stop.shop_id) and a.detail["route_id"] == str(ROUTE_ID)
    assert a.detail["run_on"] == plan.run_on.isoformat() and a.detail["staged"] == body["pending_move_ids"]
    assert a.detail["rescheduled"] == []
    text = await h.trace_text(cid)
    assert "couldn't finish the stop" in text and "once both owners say yes" in text
    # Nothing moved: no new plan version on either day, every move keeps its day with the new one only staged.
    assert await _plans() == before and await _plans(new_day) == 0
    for mid in body["pending_move_ids"]:
        m = await _move(uuid.UUID(mid))
        assert m.run_on == plan.run_on and m.pending_run_on == new_day and m.status == "approved"
        asks = await _asks(m.id)
        assert {r.shop_id for r in asks} == {m.from_shop_id, m.to_shop_id} and all(r.status == "pending" for r in asks)
        # The same words for both owners: no shop, no price.
        assert set(asks[0].message_params) <= {"qty", "item", "item_id", "from_on", "van_on", "change", "stop_id"}
        assert asks[0].message_params["change"] == asks[1].message_params["change"]
    # The route says it waits for the owners, on the plan and on the stop.
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": plan.run_on.isoformat()},
                          headers=await login(ADMIN))).json()
    assert p["version"] == plan.version and p["awaiting_owners"] is True
    assert {c["state"] for c in p["changes"]} == {"waiting_owners"}
    failed = next(s for s in p["stops"] if s["id"] == str(stop.id))
    assert failed["status"] == "retry" and failed["change"]["state"] == "waiting_owners"
    assert failed["change"]["to_run_on"] == new_day.isoformat() and len(failed["change"]["waiting_on_shop_ids"]) >= 2


async def test_shop_app_inbox_lists_the_reschedule_question(seeded, client, login):
    """Task 24: the shop app's default inbox carries the new-van-day question for its Yes/No card. The words are the
    same for both owners: no shop name, no price, no selling rate."""
    _, _, _, _, body = await _staged(client, login)
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    for shop_id in (m.to_shop_id, m.from_shop_id):
        owner = await login(await h.owner_phone_of(shop_id))
        default = (await client.get(f"/v1/shops/{shop_id}/requests", headers=owner)).json()["items"]
        mine = [r for r in default if r["kind"] == "reschedule"]
        assert mine and mine[0]["unit_price_paise"] == 0 and mine[0]["shop_id"] == str(shop_id)
        params = mine[0]["message_params"]
        assert "weekly_sales" not in params and {"qty", "item", "from_on", "van_on"} <= params.keys()
        assert not any("shop" in k for k in params)


async def test_route_changes_only_after_both_yeses(seeded, client, login):
    cid, stop, plan, before, body = await _staged(client, login)
    new_day = date.fromisoformat(body["next_visit_on"])
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    giver, taker = sorted(await _asks(m.id), key=lambda r: r.shop_id != m.from_shop_id)
    await h.answer(client, login, giver, giver.qty)
    m1 = await _move(m.id)
    assert m1.run_on == plan.run_on and m1.pending_run_on == new_day and await _plans(new_day) == 0
    assert "Waiting for the other owner" in await h.trace_text(cid)
    await h.answer(client, login, taker, taker.qty)
    m2 = await _move(m.id)
    assert m2.run_on == new_day and m2.pending_run_on is None and m2.status == "approved"
    assert "Both owners said yes" in await h.trace_text(cid)
    # The new day's route now carries the move, and only it was published.
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": new_day.isoformat()},
                          headers=await login(ADMIN))).json()
    assert any(i.get("move_id") == str(m.id) for st in p["stops"] for i in st["items"])
    assert any(c["move_id"] == str(m.id) and c["state"] == "approved" for c in p["changes"])
    async with sessionmaker()() as s:
        assert (await s.exec(select(AuditEvent).where(AuditEvent.action == "move.rescheduled",
                                                      AuditEvent.entity_id == str(m.id)))).first() is not None
    # The old day is rebuilt too (task c4): the move is listed on one day only.
    old = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": plan.run_on.isoformat()},
                            headers=await login(ADMIN))).json()
    assert old["version"] == plan.version + 1
    assert not any(i.get("move_id") == str(m.id) for st in old["stops"] for i in st["items"])


async def test_one_no_keeps_the_old_day_and_says_so(seeded, client, login):
    cid, stop, plan, before, body = await _staged(client, login)
    new_day = date.fromisoformat(body["next_visit_on"])
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    giver, taker = sorted(await _asks(m.id), key=lambda r: r.shop_id != m.from_shop_id)
    await h.answer(client, login, taker, 0)
    after = await _move(m.id)
    assert after.run_on == plan.run_on and after.pending_run_on is None and after.status == "approved"
    asks = {r.id: r for r in await _asks(m.id)}
    assert asks[taker.id].status == "declined" and asks[giver.id].status == "cancelled"
    assert await _plans(new_day) == 0
    text = await h.trace_text(cid)
    assert "said no to moving" in text and "stays on" in text
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": plan.run_on.isoformat()},
                          headers=await login(ADMIN))).json()
    failed = next(s for s in p["stops"] if s["id"] == str(stop.id))
    change = next(c for c in p["changes"] if c["move_id"] == str(m.id))
    assert change["state"] == "declined" and failed["change"]["declined_by_shop_ids"] == [str(taker.shop_id)]
    # The giver's late yes finds the question closed.
    gh = await login(await h.owner_phone_of(giver.shop_id))
    late = await client.post(f"/v1/requests/{giver.id}/answer", headers=gh, json={"accepted_qty": giver.qty})
    assert late.status_code == 409


async def test_repeat_reports_are_idempotent(seeded, client, login):
    _, stop, plan = await _committed_stop(client, login)
    key = str(uuid.uuid4())
    first = await _fail(client, login, stop, key)
    again = await _fail(client, login, stop, key)
    assert first.status_code == again.status_code == 200 and first.json() == again.json()
    async with sessionmaker()() as s:
        n = (await s.exec(select(func.count()).select_from(Request).where(Request.kind == "reschedule"))).one()
        fails = (await s.exec(select(func.count()).select_from(AuditEvent)
                              .where(AuditEvent.action == "stop.failed"))).one()
    assert n == 2 * len(first.json()["pending_move_ids"]) and fails == 1
    assert (await _fail(client, login, stop)).status_code == 409  # a new report of a closed stop
    # The other leg of the same move (the drop) fails too: its owners are not asked a second time.
    staged = set(first.json()["pending_move_ids"])
    async with sessionmaker()() as s:
        drops = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "drop"))).all()
    drop = next((d for d in drops if staged & {i["move_id"] for i in d.items}), None)
    if drop is not None:
        r = await _fail(client, login, drop)
        assert r.status_code == 200, r.text
        async with sessionmaker()() as s:
            a = (await s.exec(select(AuditEvent).where(AuditEvent.action == "stop.failed",
                                                       AuditEvent.entity_id == str(drop.id)))).one()
            assert (await s.exec(select(func.count()).select_from(Request)
                                 .where(Request.kind == "reschedule"))).one() == n + 2 * len(a.detail["staged"])
        assert not set(a.detail["staged"]) & staged


async def test_no_answer_by_the_deadline_keeps_the_old_day(seeded, client, login):
    cid, _, plan, _, body = await _staged(client, login)
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    asks = await _asks(m.id)
    await h.run(max(r.expires_at for r in asks) + timedelta(minutes=1))
    after = await _move(m.id)
    assert after.run_on == plan.run_on and after.pending_run_on is None
    assert {r.status for r in await _asks(m.id)} <= {"expired", "cancelled"}
    assert "No answer from" in await h.trace_text(cid)


async def test_a_new_van_day_is_yes_or_no(seeded, client, login):
    _, _, _, _, body = await _staged(client, login)
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    ask = (await _asks(m.id))[0]
    if ask.qty < 2:
        pytest.skip("needs a move of 2 or more")
    owner = await login(await h.owner_phone_of(ask.shop_id))
    r = await client.post(f"/v1/requests/{ask.id}/answer", headers=owner, json={"accepted_qty": 1})
    assert r.status_code == 422
    admin = await login(ADMIN)
    r = await client.post(f"/v1/demo/requests/{ask.id}/answer", headers=admin, json={"accepted_qty": 1})
    assert r.status_code == 422
    # The dashboard's demo panel can answer it, and says Simulated.
    r = await client.post(f"/v1/demo/requests/{ask.id}/answer", headers=admin, json={"accepted_qty": ask.qty})
    assert r.status_code == 200 and r.json()["simulated"] is True


async def test_simulated_yeses_commit_and_say_so(seeded, client, login):
    """The demo panel answers for both owners: the move goes on the new van, and the day book says Simulated."""
    cid, _, _, _, body = await _staged(client, login)
    new_day = date.fromisoformat(body["next_visit_on"])
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    admin = await login(ADMIN)
    for ask in await _asks(m.id):
        r = await client.post(f"/v1/demo/requests/{ask.id}/answer", headers=admin, json={"accepted_qty": ask.qty})
        assert r.status_code == 200, r.text
    after = await _move(m.id)
    assert after.run_on == new_day and after.pending_run_on is None
    assert "Both answers are in (demo answers from the dashboard)" in await h.trace_text(cid)
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": new_day.isoformat()}, headers=admin)).json()
    change = next(c for c in p["changes"] if c["move_id"] == str(m.id))
    assert change["state"] == "approved" and all(a["simulated"] for a in change["answers"])


async def test_the_other_leg_failing_after_a_no_does_not_ask_again(seeded, client, login):
    """The owners said no for the pick-up's failure; the drop of the same move fails too: no new questions."""
    _, _, plan, _, body = await _staged(client, login)
    staged = set(body["pending_move_ids"])
    async with sessionmaker()() as s:
        drops = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "drop"))).all()
    drop = next((d for d in drops if staged & {i["move_id"] for i in d.items}), None)
    if drop is None:
        pytest.skip("no drop on this plan carries a staged move")
    mid = next(uuid.UUID(i["move_id"]) for i in drop.items if i["move_id"] in staged)
    await h.answer(client, login, (await _asks(mid))[0], 0)
    before = len(await _asks(mid))
    r = await _fail(client, login, drop)
    assert r.status_code == 200, r.text
    assert str(mid) not in r.json()["pending_move_ids"] and len(await _asks(mid)) == before
    assert (await _move(mid)).pending_run_on is None


async def test_a_decided_change_shows_on_the_new_days_plan(seeded, client, login):
    """After a No the move is on neither day's van; the new day's plan still lists the change as declined."""
    _, _, _, _, body = await _staged(client, login)
    new_day = date.fromisoformat(body["next_visit_on"])
    m = await _move(uuid.UUID(body["pending_move_ids"][0]))
    await h.answer(client, login, (await _asks(m.id))[0], 0)
    # Another move goes to the new day, so it has a plan of its own.
    other = [uuid.UUID(x) for x in body["pending_move_ids"][1:]]
    if not other:
        pytest.skip("needs two staged moves")
    for ask in await _asks(other[0]):
        await h.answer(client, login, ask, ask.qty)
    p = (await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": new_day.isoformat()},
                          headers=await login(ADMIN))).json()
    states = {c["move_id"]: c["state"] for c in p["changes"]}
    assert states.get(str(m.id)) == "declined" and states.get(str(other[0])) == "approved"


# ---------------------------------------------------------------- task c4: one day per move, and the second leg


async def _plan(day: date, login, client) -> dict:
    r = await client.get(f"/v1/routes/{ROUTE_ID}/plan", params={"run_on": day.isoformat()},
                         headers=await login(ADMIN))
    assert r.status_code == 200, r.text
    return r.json()


def _legs(plan: dict, move_id: uuid.UUID) -> dict[str, dict]:
    """The stops of a plan that carry this move, by action."""
    return {st["action"]: st for st in plan["stops"] if any(i.get("move_id") == str(move_id) for i in st["items"])}


async def test_the_second_leg_says_the_owners_are_already_asked(seeded, client, login):
    """The drop of a move whose pick-up failed first: nothing new is asked, but the audit row and the answer say the
    move waits for its owners, so /delivery shows "Waiting for owners", not "Nothing to move"."""
    _, _, plan, _, body = await _staged(client, login)
    staged = set(body["pending_move_ids"])
    async with sessionmaker()() as s:
        drops = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "drop"))).all()
    drop = next((d for d in drops if staged & {i["move_id"] for i in d.items}), None)
    if drop is None:
        pytest.skip("no drop on this plan carries a staged move")
    mine = staged & {i["move_id"] for i in drop.items}
    from app.models.tables import Event

    async with sessionmaker()() as s:
        head = (await s.exec(select(func.max(Event.seq)))).one() or 0
    r = await _fail(client, login, drop)
    assert r.status_code == 200, r.text
    assert mine <= set(r.json()["pending_move_ids"]) and r.json()["awaiting_owners"] is True
    async with sessionmaker()() as s:
        a = (await s.exec(select(AuditEvent).where(AuditEvent.action == "stop.failed",
                                                   AuditEvent.entity_id == str(drop.id)))).one()
        ev = (await s.exec(select(Event).where(Event.type == "move.updated", Event.seq > head,
                                               col(Event.entity_id).in_(list(mine))))).first()
    assert mine <= set(a.detail["waiting"]) and a.detail["cancelled"] == []
    assert ev is not None and ev.payload["reason"] == "awaiting_owners"  # the office's views refresh


async def test_an_expiring_move_leaves_the_failed_day(seeded, client, login):
    """A move that would expire before the next van is cancelled at once, and the failed day's route is rebuilt
    without its other stop. The staged moves keep their day."""
    from app.models.tables import Batch, Lot

    _, stop, plan = await _committed_stop(client, login)
    ids = [uuid.UUID(i["move_id"]) for i in stop.items]
    if len(ids) < 2:
        pytest.skip("needs a stop with two moves")
    doomed = await _move(ids[0])
    async with sessionmaker()() as s:
        lot = await s.get(Lot, doomed.lot_id)
        batch = await s.get(Batch, lot.batch_id)
        batch.expiry_on = plan.run_on + timedelta(days=1)
        s.add(batch)
        await s.commit()
    r = await _fail(client, login, stop)
    assert r.status_code == 200, r.text
    body = r.json()
    assert str(doomed.id) in body["cancelled_move_ids"]
    old = await _plan(plan.run_on, login, client)
    assert old["version"] == plan.version + 1
    assert _legs(old, doomed.id) == {}  # neither the failed pick-up nor the drop that was left behind
    for mid in body["pending_move_ids"]:
        m = await _move(uuid.UUID(mid))
        assert m.run_on == plan.run_on and m.pending_run_on is not None  # no date moves without both yeses


@pytest.mark.parametrize("no_first", [True, False])
async def test_a_failed_leg_stays_failed_through_rebuilds(seeded, client, login, no_first):
    """Two moves on the failed stop: one gets both yeses (the old day is rebuilt), the other a No, in either order.
    The declined move stays on the old day's list with its failed pick-up still failed and its drop still to do."""
    _, stop, plan, _, body = await _staged(client, login)
    if len(body["pending_move_ids"]) < 2:
        pytest.skip("needs two staged moves")
    no, yes = (uuid.UUID(x) for x in body["pending_move_ids"][:2])

    async def say_no():
        await h.answer(client, login, (await _asks(no))[0], 0)

    async def say_yes():
        for ask in await _asks(yes):
            await h.answer(client, login, ask, ask.qty)

    for step in ((say_no, say_yes) if no_first else (say_yes, say_no)):
        await step()
    assert (await _move(no)).run_on == plan.run_on and (await _move(yes)).run_on != plan.run_on
    old = await _plan(plan.run_on, login, client)
    assert old["version"] > plan.version and _legs(old, yes) == {}
    legs = _legs(old, no)
    assert legs["pick_up"]["status"] == "retry" and legs["pick_up"]["fail_reason"] == "shop_closed"
    assert legs["pick_up"]["shop_id"] == str(stop.shop_id)
    assert all(st["status"] == "pending" for a, st in legs.items() if a != "pick_up")
    # The yes move is on the new day only.
    new = await _plan(date.fromisoformat(body["next_visit_on"]), login, client)
    assert set(_legs(new, yes)) == {"pick_up", "drop"} and _legs(new, no) == {}


async def test_move_events_reach_each_shop_as_its_own_side(seeded, client, login):
    """Minimal data (task c4): a committed move's events, as each of its shops' streams project them."""
    from app.models.tables import Event
    from app.realtime.events import freeze
    from app.realtime.projection import Audience, Viewer, project

    await _committed_stop(client, login)
    async with sessionmaker()() as s:
        evs = (await s.exec(select(Event).where(Event.type == "move.committed").order_by(Event.seq))).all()
        assert evs
        for ev in evs:
            rec = freeze(ev)
            giver, taker = ev.payload["from_shop_id"], ev.payload["to_shop_id"]
            for me, other in ((giver, taker), (taker, giver)):
                sid = uuid.UUID(me)
                data = project(rec, Viewer(Audience.shop, f"shop:{sid}", uuid.uuid4(), ROUTE_ID, sid))["data"]
                assert other not in str(data)
                assert set(data["document_ids"]) < set(ev.payload["document_ids"]) or \
                    len(ev.payload["document_ids"]) == 1
            assert "lot_id" not in project(rec, Viewer(Audience.shop, f"shop:{taker}", uuid.uuid4(), ROUTE_ID,
                                                       uuid.UUID(taker)))["data"]


async def test_a_day_that_is_over_is_not_rebuilt(seeded, client, login):
    """The answers come in after the failed van day is over: the new day is rebuilt, the past day is history (no new
    version, so no route update or push about it), and a No does not put the move back on a past day's plan."""
    from app.models.tables import Event, Route

    _, _, plan, _, body = await _staged(client, login)
    if len(body["pending_move_ids"]) < 2:
        pytest.skip("needs two staged moves")
    no, yes = (uuid.UUID(x) for x in body["pending_move_ids"][:2])
    async with sessionmaker()() as s:
        route = await s.get(Route, ROUTE_ID)
        route.twin_today = plan.run_on + timedelta(days=1)  # the failed van day is now over
        s.add(route)
        await s.commit()
        head = (await s.exec(select(func.max(Event.seq)))).one() or 0
    versions = await _plans(plan.run_on)
    for ask in await _asks(yes):
        await h.answer(client, login, ask, ask.qty)
    await h.answer(client, login, (await _asks(no))[0], 0)
    assert (await _move(yes)).run_on == date.fromisoformat(body["next_visit_on"])
    assert (await _move(no)).run_on == plan.run_on and await _plans(plan.run_on) == versions
    async with sessionmaker()() as s:
        days = [e.payload.get("date") for e in (await s.exec(select(Event).where(
            Event.type == "route.updated", Event.seq > head))).all()]
    assert days and plan.run_on.isoformat() not in days
