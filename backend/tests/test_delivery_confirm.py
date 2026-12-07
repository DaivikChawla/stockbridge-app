"""Task 26: the driver's count, the owner's yes (tap or code), stock at both ends, a short pick-up re-plan, a refusal."""
from __future__ import annotations

import uuid
from datetime import date

import pytest
from sqlmodel import col, select

from app.agent import handoff
from app.db import sessionmaker
from app.models.tables import AuditEvent, Delivery, Lot, Move, Request, RoutePlan, Stop
from tests import agent_helpers as h
from tests.demo_ids import ADMIN, DRIVER, ROUTE_ID, SHARMA_OWNER

pytestmark = pytest.mark.db


async def _plan(client, login) -> dict:
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(DRIVER))
    assert r.status_code == 200, r.text
    return r.json()


async def _day(client, login) -> dict:
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)
    return await _plan(client, login)


def _first(plan: dict, action: str) -> dict:
    return next(s for s in plan["stops"] if s["action"] == action and s["status"] == "pending")


def _drop_of(plan: dict, move_id: str) -> dict:
    return next(s for s in plan["stops"] if s["action"] == "drop" and any(i["move_id"] == move_id for i in s["items"]))


async def _count(client, login, plan: dict, stop: dict, counts: dict[str, int] | None = None, papers=None,
                 key: str | None = None):
    lines = [{"move_id": i["move_id"], "counted_qty": (counts or {}).get(i["move_id"], i["qty"])} for i in stop["items"]]
    headers = {**await login(DRIVER), **({"Idempotency-Key": key} if key else {})}
    return await client.post(f"/v1/stops/{stop['id']}/count", headers=headers,
                             json={"plan_version": plan["version"], "lines": lines, "batch_checked": True,
                                   "handed_over_document_ids": papers or []})


async def _owner(client, login, shop_id: str) -> dict:
    return await login(await h.owner_phone_of(uuid.UUID(shop_id)))


async def _waiting(client, login, shop_id: str) -> list[dict]:
    r = await client.get(f"/v1/shops/{shop_id}/deliveries", headers=await _owner(client, login, shop_id))
    assert r.status_code == 200, r.text
    return r.json()["items"]


async def _answer(client, login, stop: dict, accept: bool = True, code: str | None = None, as_driver=False):
    headers = await login(DRIVER) if as_driver else await _owner(client, login, stop["shop_id"])
    body = {"accept": accept, **({"code": code} if code else {})}
    return await client.post(f"/v1/stops/{stop['id']}/owner-answer", headers=headers, json=body)


async def _lot(lot_id) -> Lot:
    async with sessionmaker()() as s:
        lot = await s.get(Lot, uuid.UUID(str(lot_id)))
        assert lot is not None
        return lot


async def _move(move_id) -> Move:
    async with sessionmaker()() as s:
        m = await s.get(Move, uuid.UUID(str(move_id)))
        assert m is not None
        return m


async def test_count_waits_for_the_owner_then_stock_moves_at_both_ends(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    before = await _lot(item["lot_id"])
    papers = [d["id"] for d in stop["documents"]]
    r = await _count(client, login, plan, stop, papers=papers)
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "awaiting_owner" and "code" not in r.json()  # the driver never gets the code
    # Nothing moved yet.
    assert (await _lot(item["lot_id"])).qty == before.qty
    after = await _plan(client, login)
    shown = next(s for s in after["stops"] if s["id"] == stop["id"])
    assert shown["status"] == "awaiting_owner" and shown["counted"][item["move_id"]] == item["qty"]
    assert all(d["handed_over"] for d in shown["documents"])
    # The owner sees the count, its papers and the code.
    waiting = await _waiting(client, login, stop["shop_id"])
    assert len(waiting) == 1 and len(waiting[0]["code"]) == 4 and waiting[0]["lines"][0]["batch_code"]
    # The owner taps Confirm.
    r = await _answer(client, login, stop)
    assert r.status_code == 200, r.text
    assert r.json() == {"stop_id": stop["id"], "status": "done", "replanned": False, "awaiting_owners": False}
    lot = await _lot(item["lot_id"])
    taken = sum(i["qty"] for i in stop["items"] if i["lot_id"] == item["lot_id"])
    assert lot.qty == before.qty - taken and lot.reserved_qty == before.reserved_qty - taken
    m = await _move(item["move_id"])
    assert m.status == "picked_up" and m.picked_qty == item["qty"]
    assert await _waiting(client, login, stop["shop_id"]) == []
    # A second yes finds nothing to answer.
    assert (await _answer(client, login, stop)).json()["code"] == "not_waiting"
    # The drop: counted, then the receiver's owner reads out the code and the driver types it.
    plan = await _plan(client, login)
    drop = _drop_of(plan, item["move_id"])
    assert (await _count(client, login, plan, drop)).status_code == 200
    code = (await _waiting(client, login, drop["shop_id"]))[0]["code"]
    wrong = "0000" if code != "0000" else "1111"
    r = await _answer(client, login, drop, code=wrong, as_driver=True)
    assert r.status_code == 422 and r.json()["code"] == "wrong_code"
    r = await _answer(client, login, drop, code=code, as_driver=True)
    assert r.status_code == 200, r.text
    m = await _move(item["move_id"])
    assert m.status == "delivered" and m.delivered_qty == item["qty"]
    async with sessionmaker()() as s:
        giver = await s.get(Lot, m.lot_id)
        got = (await s.exec(select(Lot).where(Lot.shop_id == m.to_shop_id, Lot.batch_id == giver.batch_id))).one()
        assert got.qty >= item["qty"]
        a = (await s.exec(select(AuditEvent).where(AuditEvent.action == "stop.confirmed")
                          .order_by(col(AuditEvent.at)))).all()
    assert [x.detail["by_code"] for x in a] == [False, True]


async def test_driver_and_strangers_are_held_to_their_part(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    # A drop before its pick-up.
    drop = _drop_of(plan, item["move_id"])
    r = await _count(client, login, plan, drop)
    assert r.status_code == 409 and r.json()["code"] == "not_picked_up"
    # More than agreed, a missing line, an old plan version.
    r = await _count(client, login, plan, stop, {item["move_id"]: item["qty"] + 1})
    assert r.status_code == 422 and r.json()["code"] == "count_too_high"
    r = await client.post(f"/v1/stops/{stop['id']}/count", headers=await login(DRIVER),
                          json={"plan_version": plan["version"] - 1 if plan["version"] > 1 else 99,
                                "lines": [{"move_id": item["move_id"], "counted_qty": 1}], "batch_checked": True})
    assert r.status_code in (409, 422)
    # The admin may count; a shop owner may not.
    r = await client.post(f"/v1/stops/{stop['id']}/count", headers=await login(SHARMA_OWNER),
                          json={"plan_version": plan["version"], "lines": [], "batch_checked": True})
    assert r.status_code in (403, 404, 422)
    assert (await _count(client, login, plan, stop, key=str(uuid.uuid4()))).status_code == 200
    # The driver cannot refuse for the owner, nor confirm without the code.
    assert (await _answer(client, login, stop, accept=False, as_driver=True)).json()["code"] == "use_fail"
    assert (await _answer(client, login, stop, as_driver=True)).json()["code"] == "code_required"
    # Another shop's owner cannot answer, nor read this shop's counts.
    other = next(s for s in plan["stops"] if s["shop_id"] != stop["shop_id"])
    r = await client.post(f"/v1/stops/{stop['id']}/owner-answer", headers=await _owner(client, login, other["shop_id"]),
                          json={"accept": True})
    assert r.status_code == 404
    r = await client.get(f"/v1/shops/{stop['shop_id']}/deliveries", headers=await _owner(client, login, other["shop_id"]))
    assert r.status_code == 404
    r = await client.get(f"/v1/shops/{stop['shop_id']}/deliveries", headers=await login(ADMIN))
    assert r.status_code == 404  # the code is for the owner only


async def test_counting_again_replaces_the_count_and_its_code(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    key = str(uuid.uuid4())
    assert (await _count(client, login, plan, stop, key=key)).status_code == 200
    assert (await _count(client, login, plan, stop, key=key)).status_code == 200  # a replay: same answer, once
    first = (await _waiting(client, login, stop["shop_id"]))[0]["code"]
    assert (await _count(client, login, plan, stop, {item["move_id"]: max(0, item["qty"] - 1)})).status_code == 200
    async with sessionmaker()() as s:
        rows = (await s.exec(select(Delivery).where(Delivery.move_id == uuid.UUID(item["move_id"])))).all()
    assert sorted(d.status for d in rows) == ["submitted", "superseded"]
    waiting = await _waiting(client, login, stop["shop_id"])
    assert len(waiting) == 1 and waiting[0]["lines"][0]["counted_qty"] == max(0, item["qty"] - 1)
    if waiting[0]["code"] == first:  # the codes are 4 digits: a clash is possible, but the old rows are gone
        assert handoff.owner_code([d for d in rows if d.status == "superseded"]) == first
    # The owner's tap carries the code their screen showed: a tap on the old count is refused, not applied.
    if waiting[0]["code"] != first:
        r = await _answer(client, login, stop, code=first)
        assert r.status_code == 409 and r.json()["code"] == "count_changed"
    r = await _answer(client, login, stop, code=waiting[0]["code"])
    assert r.status_code == 200 and r.json()["status"] == "done"


async def test_a_short_pick_up_re_plans_the_drop_to_what_was_picked(seeded, client, login):
    plan = await _day(client, login)
    stop = next(s for s in plan["stops"] if s["action"] == "pick_up" and s["items"][0]["qty"] >= 2)
    item = stop["items"][0]
    counts = {i["move_id"]: i["qty"] for i in stop["items"]}
    counts[item["move_id"]] = item["qty"] - 1
    assert (await _count(client, login, plan, stop, counts)).status_code == 200
    r = await _answer(client, login, stop)
    assert r.status_code == 200 and r.json()["replanned"] is True
    after = await _plan(client, login)
    assert after["version"] == plan["version"] + 1
    drop = _drop_of(after, item["move_id"])
    assert next(i for i in drop["items"] if i["move_id"] == item["move_id"])["qty"] == item["qty"] - 1
    assert drop["status"] == "pending"
    # The pick-up stays on the day as done.
    done = [s for s in after["stops"] if s["action"] == "pick_up" and any(i["move_id"] == item["move_id"]
                                                                         for i in s["items"])]
    assert [s["status"] for s in done] == ["done"]
    # A drop counted short is flagged, not re-planned.
    assert (await _count(client, login, after, drop, {item["move_id"]: 0})).status_code == 200
    assert (await _answer(client, login, drop)).json()["replanned"] is False
    assert (await _move(item["move_id"])).status == "discrepancy"
    # A later rebuild of the day keeps both legs done.
    final = await _plan(client, login)
    legs = [s for s in final["stops"] if any(i["move_id"] == item["move_id"] for i in s["items"])]
    assert {s["status"] for s in legs} == {"done"}


async def test_none_picked_cancels_the_move_and_releases_it(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    before = await _lot(item["lot_id"])
    assert (await _count(client, login, plan, stop, {i["move_id"]: 0 for i in stop["items"]})).status_code == 200
    assert (await _answer(client, login, stop)).status_code == 200
    m = await _move(item["move_id"])
    assert m.status == "cancelled"
    lot = await _lot(item["lot_id"])
    taken = sum(i["qty"] for i in stop["items"] if i["lot_id"] == item["lot_id"])
    assert lot.qty == before.qty and lot.reserved_qty == before.reserved_qty - taken
    after = await _plan(client, login)
    assert not [s for s in after["stops"] if s["action"] == "drop" and any(i["move_id"] == item["move_id"]
                                                                          for i in s["items"])]


async def test_owner_says_not_right_goes_to_the_failed_stop_flow(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    before = await _lot(item["lot_id"])
    assert (await _count(client, login, plan, stop)).status_code == 200
    r = await _answer(client, login, stop, accept=False)
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "retry"
    async with sessionmaker()() as s:
        st = await s.get(Stop, uuid.UUID(stop["id"]))
        assert st.status == "retry" and st.fail_reason == "owner_refused"
        rows = (await s.exec(select(Delivery).where(Delivery.move_id == uuid.UUID(item["move_id"])))).all()
        asks = (await s.exec(select(Request).where(Request.move_id == uuid.UUID(item["move_id"]),
                                                   Request.kind == "reschedule"))).all()
        plans = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID))).all()
    assert [d.status for d in rows] == ["disputed"]
    assert (await _lot(item["lot_id"])).qty == before.qty  # nothing moved
    m = await _move(item["move_id"])
    assert m.status == "approved"
    assert m.pending_run_on is not None  # still sellable on the next van: both owners asked, the day unchanged
    assert len(asks) == 2
    assert max(p.version for p in plans if p.run_on == m.run_on) == plan["version"]


async def test_driver_reports_a_refusal_while_the_count_waits(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    assert (await _count(client, login, plan, stop)).status_code == 200
    r = await client.post(f"/v1/stops/{stop['id']}/fail", headers=await login(DRIVER), json={"reason": "owner_refused"})
    assert r.status_code == 200, r.text
    async with sessionmaker()() as s:
        rows = (await s.exec(select(Delivery).where(Delivery.stop_id == uuid.UUID(stop["id"])))).all()
    assert {d.status for d in rows} == {"superseded"}
    assert await _waiting(client, login, stop["shop_id"]) == []


async def test_five_wrong_codes_lock_the_code(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    assert (await _count(client, login, plan, stop)).status_code == 200
    code = (await _waiting(client, login, stop["shop_id"]))[0]["code"]
    wrong = "0000" if code != "0000" else "1111"
    for _ in range(5):
        assert (await _answer(client, login, stop, code=wrong, as_driver=True)).status_code == 422
    r = await _answer(client, login, stop, code=code, as_driver=True)
    assert r.status_code == 429
    assert (await _answer(client, login, stop)).status_code == 200  # the owner's own tap still works


async def test_a_failed_drop_keeps_the_units_in_the_van_and_asks_both_owners(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    assert (await _count(client, login, plan, stop)).status_code == 200
    assert (await _answer(client, login, stop)).status_code == 200
    plan = await _plan(client, login)
    drop = _drop_of(plan, item["move_id"])
    r = await client.post(f"/v1/stops/{drop['id']}/fail", headers=await login(DRIVER), json={"reason": "shop_closed"})
    assert r.status_code == 200, r.text
    m = await _move(item["move_id"])
    assert m.status == "picked_up"  # still in the van
    body = r.json()
    assert body["awaiting_owners"] and item["move_id"] in body["pending_move_ids"] and m.pending_run_on is not None
    assert len(await _asks(item["move_id"])) == 2


async def _asks(move_id: str) -> list[Request]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(Request).where(Request.move_id == uuid.UUID(move_id),
                                                        Request.kind == "reschedule"))).all())


async def test_both_yeses_put_only_the_drop_on_the_new_van(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    assert (await _count(client, login, plan, stop)).status_code == 200
    assert (await _answer(client, login, stop)).status_code == 200
    plan = await _plan(client, login)
    drop = _drop_of(plan, item["move_id"])
    assert (await client.post(f"/v1/stops/{drop['id']}/fail", headers=await login(DRIVER),
                              json={"reason": "shop_closed"})).status_code == 200
    for ask in await _asks(item["move_id"]):
        owner = await login(await h.owner_phone_of(ask.shop_id))
        r = await client.post(f"/v1/requests/{ask.id}/answer", headers=owner, json={"accepted_qty": ask.qty})
        assert r.status_code == 200, r.text
    m = await _move(item["move_id"])
    assert m.status == "picked_up" and m.pending_run_on is None and m.run_on != date.fromisoformat(plan["run_on"])
    async with sessionmaker()() as s:
        rp = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID, RoutePlan.run_on == m.run_on)
                           .order_by(col(RoutePlan.version).desc()))).first()
        stops = (await s.exec(select(Stop).where(Stop.route_plan_id == rp.id))).all()
    mine = [st for st in stops if any(i["move_id"] == item["move_id"] for i in st.items)]
    assert [(st.action, st.status) for st in mine] == [("drop", "pending")]
    assert mine[0].items[0]["qty"] == item["qty"]


async def test_a_pick_up_count_waits_while_its_drop_is_being_rescheduled(seeded, client, login):
    plan = await _day(client, login)
    stop = _first(plan, "pick_up")
    item = stop["items"][0]
    assert (await _count(client, login, plan, stop)).status_code == 200
    # The drop fails before the pick-up's owner answered: the move's new van day goes to both owners (task c3).
    drop = _drop_of(plan, item["move_id"])
    r = await client.post(f"/v1/stops/{drop['id']}/fail", headers={**await login(DRIVER), "Idempotency-Key": str(uuid.uuid4())},
                          json={"reason": "shop_closed"})
    assert r.status_code == 200, r.text
    if (await _move(item["move_id"])).pending_run_on is None:
        return  # the move could not sell in time on a later day and was cancelled instead: nothing left to confirm
    r = await _answer(client, login, stop)
    assert r.status_code == 409 and r.json()["code"] == "move_rescheduling"
    assert (await _move(item["move_id"])).status == "approved"
