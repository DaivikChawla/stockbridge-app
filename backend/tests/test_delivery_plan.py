"""The delivery app's day (prompt 25): `GET /v1/routes/{id}/delivery-plan`."""
from __future__ import annotations

import uuid

import pytest
from sqlmodel import col, select

from app.db import sessionmaker
from app.models.tables import AppUser, Document, Route, RoutePlan, Stop, UserScope
from tests import agent_helpers as h
from tests.demo_ids import ACCOUNTANT, ADMIN, DISTRIBUTOR_ID, DRIVER, ROUTE_ID, SHARMA_OWNER

pytestmark = pytest.mark.db

PRICE_WORDS = ("price", "paise", "amount", "mrp", "rate", "total")


async def _plan(client, login):
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)


def _keys(value) -> set[str]:
    if isinstance(value, dict):
        return set(value) | {k for v in value.values() for k in _keys(v)}
    if isinstance(value, list):
        return {k for v in value for k in _keys(v)}
    return set()


async def test_driver_gets_names_places_batches_and_papers_without_prices(seeded, client, login):
    await _plan(client, login)
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(DRIVER))
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["route_name"].startswith("Route 4") and body["synthetic"] is True
    stops = body["stops"]
    assert stops and [s["seq"] for s in stops] == sorted(s["seq"] for s in stops)
    assert stops[0]["action"] == "pick_up"
    for s in stops:
        assert s["shop_name"] and s["address"] and 12 < s["lat"] < 14 and 77 < s["lng"] < 78
        for it in s["items"]:
            assert it["batch_code"] and it["expiry_on"] and it["qty"] > 0 and it["kind"] == s["action"]
    # Papers: each is a draft for this stop's shop and one of its moves.
    async with sessionmaker()() as ses:
        docs = {d.id: d for d in (await ses.exec(select(Document))).all()}
    papers = [(s, p) for s in stops for p in s["documents"]]
    assert papers, "the committed moves have drafts to hand over"
    for s, p in papers:
        d = docs[uuid.UUID(p["id"])]
        assert s["shop_id"] in (str(d.shop_id), str(d.counterparty_shop_id))
        assert str(d.move_id) in {it["move_id"] for it in s["items"]} and d.status != "void"
        if d.type == "credit_note":
            assert s["action"] == "pick_up"
        if d.type == "invoice":
            assert s["action"] == "drop"
        assert set(p) == {"id", "type", "number", "handed_over"}  # no amounts
    # The driver projection: no prices, amounts or rates anywhere.
    assert not [k for k in _keys(body) if any(w in k for w in PRICE_WORDS)]


async def test_newest_version_wins_and_run_on_filters(seeded, client, login):
    await _plan(client, login)
    async with sessionmaker()() as s:
        rp = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID)
                           .order_by(col(RoutePlan.version).desc()))).first()
        assert rp is not None
        newer = RoutePlan(distributor_id=DISTRIBUTOR_ID, route_id=ROUTE_ID, run_on=rp.run_on, version=rp.version + 1,
                          driver_user_id=rp.driver_user_id)
        s.add(newer)
        await s.flush()
        old = (await s.exec(select(Stop).where(Stop.route_plan_id == rp.id).order_by(Stop.seq))).all()
        last = old[-1]
        s.add(Stop(distributor_id=DISTRIBUTOR_ID, route_plan_id=newer.id, seq=1, shop_id=last.shop_id,
                   action=last.action, items=last.items, status="pending", changed_in_version=newer.version))
        await s.commit()
        run_on = rp.run_on
    dh = await login(DRIVER)
    body = (await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=dh)).json()
    assert body["version"] == newer.version and len(body["stops"]) == 1
    assert body["stops"][0]["changed_in_version"] == newer.version
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=dh, params={"run_on": run_on.isoformat()})
    assert r.json()["version"] == newer.version
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=dh, params={"run_on": "2020-01-01"})
    assert r.status_code == 404


async def test_no_plan_is_404(seeded, client, login):
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(DRIVER))
    assert r.status_code == 404
    assert r.json()["code"] == "not_found"


async def test_only_the_admin_and_the_plans_driver_read_it(seeded, client, login):
    await _plan(client, login)
    assert (await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(ADMIN))).status_code == 200
    assert (await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(DRIVER))).status_code == 200
    # The accountant sees the route but not the driver's day.
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login(ACCOUNTANT))
    assert r.status_code == 403
    assert (await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan",
                             headers=await login(SHARMA_OWNER))).status_code == 404
    # A second delivery partner on another route of the same distributor sees nothing of this one.
    async with sessionmaker()() as s:
        other = Route(distributor_id=DISTRIBUTOR_ID, name="Route 9", depot_lat=12.9, depot_lng=77.6, visit_days=[1])
        s.add(other)
        user = AppUser(distributor_id=DISTRIBUTOR_ID, phone="+919000000099", name="Ravi", role="delivery_partner")
        s.add(user)
        await s.flush()
        s.add(UserScope(distributor_id=DISTRIBUTOR_ID, user_id=user.id, route_id=other.id))
        await s.commit()
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login("+919000000099"))
    assert r.status_code == 404
    # A second delivery partner scoped to this same route, but not the plan's driver, sees no plan either.
    async with sessionmaker()() as s:
        second = AppUser(distributor_id=DISTRIBUTOR_ID, phone="+919000000098", name="Suresh", role="delivery_partner")
        s.add(second)
        await s.flush()
        s.add(UserScope(distributor_id=DISTRIBUTOR_ID, user_id=second.id, route_id=uuid.UUID(str(ROUTE_ID))))
        await s.commit()
    r = await client.get(f"/v1/routes/{ROUTE_ID}/delivery-plan", headers=await login("+919000000098"))
    assert r.status_code == 404
    assert r.json()["code"] == "not_found"
