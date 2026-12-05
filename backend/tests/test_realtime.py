"""Live streams over a real server: role filtering, resume without gaps, ordering, SSE, eviction (prompt 13).

Signed in as Manjunatha Provisions (key bansal), nothing about Sri Sai Super Mart (key sharma) may arrive, live or replayed.
"""
from __future__ import annotations

import asyncio
import json
import uuid

import pytest
import sqlalchemy as sa
from sqlalchemy import delete, update
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AppUser, Event, Shop, UserScope
from app.realtime import routes, stream
from app.writes import EventDraft
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL,
    BANSAL_LOT,
    BANSAL_OWNER,
    CAFE_HELPER,
    DHILLON,
    DRIVER,
    ROUTE_ID,
    SHARMA,
    SHARMA_LOT,
    SHARMA_OWNER,
)

pytestmark = pytest.mark.db

ROUTE = f"/v1/ws/route/{ROUTE_ID}"
SHOP_SHARMA = f"/v1/ws/shop/{SHARMA}"
SHOP_BANSAL = f"/v1/ws/shop/{BANSAL}"


async def db_events(channel: str) -> list[Event]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(Event).where(sa.literal(channel) == sa.any_(Event.audiences)).order_by(Event.seq))).all())


def keys(obj) -> set[str]:
    if isinstance(obj, dict):
        return set(obj) | set().union(*(keys(v) for v in obj.values()))
    if isinstance(obj, list):
        return set().union(*(keys(v) for v in obj)) if obj else set()
    return set()


# ---------------------------------------------------------------- contract


def test_stream_paths_are_pinned():
    from app.main import app

    paths = {r.path for r in routes.router.routes}  # the live tests below connect to them through the app
    assert {"/v1/ws/route/{route_id}", "/v1/ws/shop/{shop_id}"} <= paths
    spec = app.openapi()["paths"]
    for p in ("/v1/routes/{route_id}/events/stream", "/v1/shops/{shop_id}/events/stream",
              "/v1/routes/{route_id}/events", "/v1/shops/{shop_id}/events"):
        assert p in spec


# ---------------------------------------------------------------- who may open what


async def test_stream_access_rules(live, monkeypatch):
    async def close_code(path: str, phone: str | None, first=None) -> int | None:
        msg = first if first is not None else {"type": "auth", "token": await live.token(phone), "last_seq": None}
        ws = await live.raw(path, msg)
        try:
            async with asyncio.timeout(3):
                while True:
                    await ws.recv()
        except Exception:  # noqa: BLE001
            return ws.close_code

    assert await close_code(SHOP_SHARMA, BANSAL_OWNER) == 4404          # another shop: not found
    assert await close_code(f"/v1/ws/shop/{uuid.uuid4()}", BANSAL_OWNER) == 4404
    assert await close_code(ROUTE, BANSAL_OWNER) == 4404                # a shop can't open the route stream
    assert await close_code(SHOP_SHARMA, ADMIN) == 4403                 # office uses the route stream
    assert await close_code(SHOP_SHARMA, DRIVER) == 4403                # drivers never get a shop's stream
    assert await close_code(f"/v1/ws/shop/{DHILLON}", CAFE_HELPER) == 4403  # café helpers: REST only
    assert await close_code(ROUTE, None, {"type": "auth", "token": "nope", "last_seq": None}) == 4401
    assert await close_code(ROUTE, None, {"type": "hello"}) == 4400
    assert await close_code(ROUTE, None, "not json") == 4400
    assert await close_code(ROUTE, None, {"type": "auth", "token": "x", "last_seq": -1}) == 4400
    monkeypatch.setattr(routes, "AUTH_TIMEOUT_S", 0.3)
    ws = await live.raw(ROUTE, None)
    with pytest.raises(Exception):  # noqa: B017
        await asyncio.wait_for(ws.recv(), 3)
    assert ws.close_code == 4408
    # The allowed ones open.
    for path, phone in ((ROUTE, ADMIN), (ROUTE, ACCOUNTANT), (ROUTE, DRIVER), (SHOP_SHARMA, SHARMA_OWNER)):
        s = await live.ws(path, phone)
        assert s.first == {"type": "ready", "head_seq": 0, "route_id": str(ROUTE_ID)} and s.before == []
        await s.close()


# ---------------------------------------------------------------- role filtering


async def test_a_shop_only_gets_its_own_events(live):
    bansal = await live.ws(SHOP_BANSAL, BANSAL_OWNER)
    sharma = await live.ws(SHOP_SHARMA, SHARMA_OWNER)
    office = await live.ws(ROUTE, ADMIN)
    driver = await live.ws(ROUTE, DRIVER)

    assert (await live.count(SHARMA_OWNER, SHARMA_LOT, 5)).json()["status"] == "applied"
    got = await sharma.next()
    assert got["type"] == "stock.changed" and got["data"]["shop_id"] == str(SHARMA)
    assert got["channel"] == f"shop:{SHARMA}"
    seen = await office.next()
    assert seen["seq"] == got["seq"] and seen["actor_id"] is not None   # the office sees who acted
    assert await bansal.quiet() == []      # Sharma's stock never reaches Bansal
    assert await driver.quiet() == []      # nor the driver

    await live.count(BANSAL_OWNER, BANSAL_LOT, 1)
    mine = await bansal.next()
    assert mine["type"] == "stock.changed" and mine["data"]["shop_id"] == str(BANSAL)
    assert mine["actor_id"] is not None    # Bansal's own action
    assert await sharma.quiet() == []
    for s in (bansal, sharma, office, driver):
        await s.close()


async def test_projection_on_the_wire(live):
    """Synthetic events of the types later prompts emit: each audience gets only its slice."""
    bansal = await live.ws(SHOP_BANSAL, BANSAL_OWNER)
    sharma = await live.ws(SHOP_SHARMA, SHARMA_OWNER)
    admin = await live.ws(ROUTE, ADMIN)
    accountant = await live.ws(ROUTE, ACCOUNTANT)
    driver = await live.ws(ROUTE, DRIVER)
    route, delivery = f"route:{ROUTE_ID}", f"delivery:{ROUTE_ID}"

    sale = {"shop_id": str(SHARMA), "day": "2026-12-12", "status": "saved", "total_paise": 4200,
            "payer_name": "R. Kumar", "lines": [{"item_id": "surf_20", "qty": 2, "price_paise": 1000, "heard": "surf"}],
            "item_qty": [{"item_id": "surf_20", "qty": 2}]}
    await live.emit([EventDraft("sale.saved", "sale", str(uuid.uuid4()), [route, f"shop:{SHARMA}"], sale)])
    full = await sharma.next()
    assert full["data"]["lines"][0]["heard"] == "surf"            # the shop sees its own bill
    office = await admin.next()
    assert office["data"] == {"shop_id": str(SHARMA), "day": "2026-12-12", "status": "saved",
                              "item_qty": [{"item_id": "surf_20", "qty": 2}]}  # totals only, no lines, no payer
    assert await accountant.quiet(0.4) == [] and await bansal.quiet(0.4) == [] and await driver.quiet(0.4) == []

    plan = {"plan_id": "p1", "version": 3, "date": "2026-12-12", "changed_stop_ids": ["s2"],
            "office": {"value_at_risk_paise": 501800},
            "stops": [
                {"stop_id": "s1", "shop_id": str(SHARMA), "shop_name": "Sri Sai Super Mart", "order": 1,
                 "items": [{"item_id": "horlicks_500", "qty": 3, "mrp_paise": 28500, "selling_rate": 0.2}],
                 "value_paise": 85500, "by_shop": {str(SHARMA): {"note": "x"}}},
                {"stop_id": "s2", "shop_id": str(BANSAL), "shop_name": "Manjunatha Provisions", "order": 2,
                 "items": [{"item_id": "horlicks_500", "qty": 3, "price": {"paise": 28500}}]}]}
    await live.emit([EventDraft("route.updated", "route_plan", "p1", [route, delivery, f"shop:{SHARMA}",
                                                                       f"shop:{BANSAL}"], plan, 3)])
    d = await driver.next()
    assert keys(d["data"]) == {"plan_id", "version", "date", "changed_stop_ids", "stops", "stop_id", "shop_id",
                               "shop_name", "order", "items", "item_id", "qty"}  # no price, rate or value at all
    b = await bansal.next()
    assert b["data"]["stop"]["shop_id"] == str(BANSAL) and "stops" not in b["data"]
    assert str(SHARMA) not in json.dumps(b["data"]) and "office" not in b["data"]
    s = await sharma.next()
    assert s["data"]["stop"]["note"] == "x" and "value_at_risk_paise" not in json.dumps(s["data"])
    a = await admin.next()
    assert a["data"]["office"]["value_at_risk_paise"] == 501800
    acc = await accountant.next()
    assert "selling_rate" not in json.dumps(acc["data"]) and "office" not in acc["data"]
    assert acc["actor_id"] is None and a["actor_id"] is None

    # A request addressed to Sharma, sent to both shop channels by mistake: Bansal still gets nothing.
    await live.emit([EventDraft("request.created", "request", "r1", [route, f"shop:{SHARMA}", f"shop:{BANSAL}"],
                                {"shop_id": str(SHARMA), "kind": "take", "qty": 4})])
    assert (await sharma.next())["type"] == "request.created"
    assert await bansal.quiet(0.4) == [] and await driver.quiet(0.4) == []
    for x in (bansal, sharma, admin, accountant, driver):
        await x.close()


async def test_demo_reset_reaches_every_stream(live):
    socks = [await live.ws(SHOP_BANSAL, BANSAL_OWNER), await live.ws(ROUTE, DRIVER), await live.ws(ROUTE, ADMIN)]
    r = await live.http.post("/v1/demo/reset?today=2026-12-12", headers=await live.h(ADMIN))
    assert r.status_code == 200
    for s in socks:
        msg = await s.next()
        assert msg["type"] == "demo.reset" and msg["data"] == {}
        await s.close()


# ---------------------------------------------------------------- resume and ordering


async def test_resume_after_disconnect_has_no_gaps(live):
    s = await live.ws(SHOP_SHARMA, SHARMA_OWNER)
    await live.count(SHARMA_OWNER, SHARMA_LOT, 8)
    last = (await s.next())["seq"]
    await s.close()

    for qty in (7, 6, 5):                       # missed while offline
        await live.count(SHARMA_OWNER, SHARMA_LOT, qty)
    await live.count(BANSAL_OWNER, BANSAL_LOT, 2)  # not Sharma's: must not be replayed to Sharma
    missed = [e.seq for e in await db_events(f"shop:{SHARMA}") if e.seq > last]
    assert len(missed) == 3

    again = await live.ws(SHOP_SHARMA, SHARMA_OWNER, last_seq=last)
    assert [e["seq"] for e in again.before] == missed
    assert all(e["data"]["shop_id"] == str(SHARMA) for e in again.before)
    assert again.first["type"] == "ready" and again.first["head_seq"] >= missed[-1]
    await live.count(SHARMA_OWNER, SHARMA_LOT, 4)
    nxt = await again.next()
    assert nxt["seq"] > missed[-1]                # live continues after the replay
    assert await again.quiet(0.4) == []          # and nothing twice
    await again.close()


async def test_replay_never_leaks_another_shop(live):
    await live.count(SHARMA_OWNER, SHARMA_LOT, 3)
    s = await live.ws(SHOP_BANSAL, BANSAL_OWNER, last_seq=0)
    assert s.before == [] and s.first["type"] == "ready"
    page = (await live.http.get(f"/v1/shops/{BANSAL}/events?after_seq=0", headers=await live.h(BANSAL_OWNER))).json()
    assert page["events"] == [] and page["head_seq"] >= 1 and page["cursor"] == page["head_seq"]
    assert (await live.http.get(f"/v1/shops/{SHARMA}/events", headers=await live.h(BANSAL_OWNER))).status_code == 404
    mine = (await live.http.get(f"/v1/shops/{SHARMA}/events", headers=await live.h(SHARMA_OWNER))).json()
    assert [e["type"] for e in mine["events"]] == ["stock.changed"]
    await s.close()


async def test_resync_when_the_gap_cannot_be_replayed(live, monkeypatch):
    for qty in (8, 7, 6):
        await live.count(SHARMA_OWNER, SHARMA_LOT, qty)
    head = (await db_events(f"route:{ROUTE_ID}"))[-1].seq
    ahead = await live.ws(ROUTE, ADMIN, last_seq=head + 50)        # from another database or before a reset
    assert ahead.first == {"type": "resync", "head_seq": head, "route_id": str(ROUTE_ID)} and ahead.before == []
    monkeypatch.setattr(stream, "REPLAY_MAX", 2)
    big = await live.ws(ROUTE, ADMIN, last_seq=0)                  # too many to replay
    assert big.first["type"] == "resync"
    monkeypatch.setattr(stream, "REPLAY_MAX", 500)
    async with sessionmaker()() as ses:                            # retention purged the oldest
        await ses.exec(delete(Event).where(Event.seq <= head - 1))
        await ses.commit()
    old = await live.ws(ROUTE, ADMIN, last_seq=0)
    assert old.first["type"] == "resync"
    ok = await live.ws(ROUTE, ADMIN, last_seq=head - 1)            # the oldest kept follows it: replayable
    assert ok.first["type"] == "ready" and [e["seq"] for e in ok.before] == [head]
    for x in (ahead, big, old, ok):
        await x.close()


async def test_events_arrive_in_seq_order_under_concurrent_writes(live):
    office = await live.ws(ROUTE, ADMIN)
    sharma = await live.ws(SHOP_SHARMA, SHARMA_OWNER)
    writes = []
    for i in range(10):
        writes.append(live.count(SHARMA_OWNER, SHARMA_LOT, 20 + i))
        writes.append(live.count(BANSAL_OWNER, BANSAL_LOT, 20 + i))
    await asyncio.gather(*writes)
    route_seqs = [e.seq for e in await db_events(f"route:{ROUTE_ID}")]
    sharma_seqs = [e.seq for e in await db_events(f"shop:{SHARMA}")]
    assert len(route_seqs) >= 2
    got = [e["seq"] for e in await office.take(len(route_seqs))]
    assert got == route_seqs == sorted(route_seqs)
    assert [e["seq"] for e in await sharma.take(len(sharma_seqs))] == sharma_seqs
    assert await office.quiet(0.4) == []
    await office.close()
    await sharma.close()


# ---------------------------------------------------------------- heartbeat and access changes


async def test_ping_pong_and_heartbeat(live):
    s = await live.ws(ROUTE, ADMIN)
    await s.ws.send(json.dumps({"type": "ping"}))
    seen = set()
    async with asyncio.timeout(3):
        while {"pong", "ping"} - seen:
            seen.add(json.loads(await s.ws.recv())["type"])
    await s.close()


async def test_scope_change_ends_the_stream_at_once(live):
    s = await live.ws(SHOP_BANSAL, BANSAL_OWNER)
    async with sessionmaker()() as ses:
        owner = (await ses.exec(select(AppUser).where(AppUser.phone == BANSAL_OWNER))).one()
    r = await live.http.patch(f"/v1/users/{owner.id}", headers=await live.h(ADMIN), json={"locale": "en"})
    assert r.status_code == 200
    assert await s.closed_with(1.0) == 4001          # evicted, not after the next heartbeat
    s = await live.ws(SHOP_BANSAL, BANSAL_OWNER)      # same scope: may reconnect
    await live.http.patch(f"/v1/users/{owner.id}", headers=await live.h(ADMIN), json={"shop_ids": [str(DHILLON)]})
    assert await s.closed_with(1.0) == 4001
    ws = await live.raw(SHOP_BANSAL, {"type": "auth", "token": await live.token(BANSAL_OWNER), "last_seq": None})
    with pytest.raises(Exception):  # noqa: B017
        await asyncio.wait_for(ws.recv(), 3)
    assert ws.close_code == 4404                     # no longer Bansal's


async def test_heartbeat_backstop_catches_changes_made_outside_the_api(live):
    s = await live.ws(SHOP_SHARMA, SHARMA_OWNER)
    async with sessionmaker()() as ses:
        owner = (await ses.exec(select(AppUser).where(AppUser.phone == SHARMA_OWNER))).one()
        await ses.exec(delete(UserScope).where(UserScope.user_id == owner.id))
        await ses.commit()
    await live.count(BANSAL_OWNER, BANSAL_LOT, 3)
    assert await s.closed_with(2.0) == 4404
    d = await live.ws(ROUTE, DRIVER)
    async with sessionmaker()() as ses:
        await ses.exec(update(AppUser).where(AppUser.phone == DRIVER).values(disabled_at=owner.created_at))
        await ses.commit()
    assert await d.closed_with(2.0) == 4401


async def test_slow_consumer_is_closed_and_can_resume(live, monkeypatch):
    from app.realtime import hub

    monkeypatch.setattr(hub, "QUEUE_MAX", 2)
    s = await live.ws(ROUTE, ADMIN)
    # One publish of 4 events enqueues them all before the stream can read any: the queue overflows.
    drafts = [EventDraft("stock.changed", "lot", f"l{i}", [f"route:{ROUTE_ID}"], {"shop_id": str(SHARMA)})
              for i in range(4)]
    evs = await live.emit(drafts)
    got = []
    try:
        async with asyncio.timeout(3):
            while True:
                got.append(await s.next())
    except Exception:  # noqa: BLE001
        pass
    assert s.ws.close_code == 1013
    last = got[-1]["seq"] if got else 0
    monkeypatch.setattr(hub, "QUEUE_MAX", 1000)
    again = await live.ws(ROUTE, ADMIN, last_seq=last, route_id=ROUTE_ID)  # resume: the rest, replayed
    assert [e["seq"] for e in again.before] == [e.seq for e in evs if e.seq > last]
    await again.close()


async def test_a_shop_that_moves_route_resyncs_and_ignores_the_old_route(live):
    from app.models.tables import Route

    other = uuid.uuid4()
    async with sessionmaker()() as ses:
        old = await ses.get(Route, ROUTE_ID)
        ses.add(Route(id=other, distributor_id=old.distributor_id, name="Route 5, Banashankari", depot_lat=12.92,
                      depot_lng=77.55))
        await ses.commit()
    await live.count(BANSAL_OWNER, BANSAL_LOT, 4)
    s = await live.ws(SHOP_BANSAL, BANSAL_OWNER)
    last = s.first["head_seq"]
    async with sessionmaker()() as ses:                          # the API can't move a shop yet; the DB can
        await ses.exec(update(Shop).where(Shop.id == BANSAL).values(route_id=other))
        await ses.commit()
    assert await s.closed_with(2.0) == 4001                      # the heartbeat sees the stream is on the old route
    moved = await live.ws(SHOP_BANSAL, BANSAL_OWNER, last_seq=last, route_id=ROUTE_ID)
    assert moved.first == {"type": "resync", "head_seq": 0, "route_id": str(other)}   # old cursor can't be used
    # An event still in flight on the old route for this shop: never delivered, and it doesn't move the cursor.
    await live.emit([EventDraft("stock.changed", "lot", "x", [f"route:{ROUTE_ID}", f"shop:{BANSAL}"],
                                {"shop_id": str(BANSAL)})])
    [ev] = await live.emit([EventDraft("stock.changed", "lot", "y", [f"route:{other}", f"shop:{BANSAL}"],
                                       {"shop_id": str(BANSAL)})], route_id=other)
    got = await moved.next()
    assert got["seq"] == ev.seq == 1 and got["entity_id"] == "y"
    await moved.close()


# ---------------------------------------------------------------- SSE


async def _sse(live, path: str, phone: str, headers: dict | None = None, n_events: int = 1, trigger=None):
    out, control = [], []
    h = {**await live.h(phone), **(headers or {})}
    async with live.http.stream("GET", path, headers=h, timeout=10) as r:
        assert r.status_code == 200 and r.headers["content-type"].startswith("text/event-stream")
        block: dict = {}
        async with asyncio.timeout(5):
            async for line in r.aiter_lines():
                if line.startswith(("id:", "event:", "data:")):
                    k, _, v = line.partition(": ")
                    block[k] = v
                    continue
                if line == "" and "data" in block:
                    msg = json.loads(block["data"])
                    if block.get("event") in ("ready", "resync"):
                        control.append(msg)
                        if trigger:
                            await trigger()
                    elif block.get("event") != "ping":
                        assert block["id"] == str(msg["seq"])
                        out.append(msg)
                        if len(out) >= n_events:
                            break
                    block = {}
    return out, control


async def test_sse_stream_and_resume(live):
    async def write():
        await live.count(SHARMA_OWNER, SHARMA_LOT, 6)

    evs, ctl = await _sse(live, f"/v1/shops/{SHARMA}/events/stream", SHARMA_OWNER, trigger=write)
    assert ctl[0]["type"] == "ready" and evs[0]["type"] == "stock.changed"
    first = evs[0]["seq"]
    await live.count(SHARMA_OWNER, SHARMA_LOT, 5)
    evs2, ctl2 = await _sse(live, f"/v1/shops/{SHARMA}/events/stream", SHARMA_OWNER,
                            headers={"Last-Event-ID": str(first)})
    assert evs2[0]["seq"] > first and evs2[0]["data"]["shop_id"] == str(SHARMA)
    # Same rules as the socket.
    r = await live.http.get(f"/v1/shops/{SHARMA}/events/stream", headers=await live.h(BANSAL_OWNER))
    assert r.status_code == 404
    assert (await live.http.get(f"/v1/routes/{ROUTE_ID}/events/stream")).status_code == 401
    route_evs, _ = await _sse(live, f"/v1/routes/{ROUTE_ID}/events/stream?after_seq=0", ADMIN, n_events=2)
    assert [e["seq"] for e in route_evs] == sorted(e["seq"] for e in route_evs)
