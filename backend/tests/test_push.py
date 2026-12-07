"""FCM push: device registration, who gets a push, and what it carries (prompt 13).

No Firebase project exists yet, so sends go to a fake sender. `to_message` is checked against the real
Firebase Admin types: data-only, Android priority high.
"""
from __future__ import annotations

import asyncio
import uuid

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AppUser, DeviceToken
from app.realtime.events import EventType
from app.realtime.hub import LocalBroker
from app.realtime.push import OffSender, Push, PushDispatcher, to_message
from app.writes import EventDraft
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL,
    BANSAL_OWNER,
    CAFE_HELPER,
    DHILLON,
    DRIVER,
    ROUTE_ID,
    SHARMA,
    SHARMA_OWNER,
)

ALLOWED_DATA = {"type", "seq", "route_id", "entity", "entity_id", "deep_link", "shop_id", "user_id"}


class FakeSender:
    name = "fake"

    def __init__(self, dead: set[str] | None = None) -> None:
        self.sent: list[Push] = []
        self.dead = dead or set()

    def send(self, pushes: list[Push]) -> list[str]:
        self.sent += pushes
        return [p.token for p in pushes if p.token in self.dead]


def tok(name: str) -> str:
    return f"fcm-token-{name}-" + "x" * 40


def test_message_is_data_only_and_high_priority():
    msg = to_message(Push(tok("a"), {"type": "request.created", "seq": "3"}, None))
    assert msg.notification is None and msg.data == {"type": "request.created", "seq": "3"}
    assert msg.android.priority == "high" and msg.android.notification is None


def test_off_sender_sends_nothing():
    assert OffSender().send([Push(tok("a"), {"type": "route.updated"})]) == []


@pytest.mark.db
async def test_device_registration(seeded, client, login):
    h = await login(BANSAL_OWNER)
    r = await client.post("/v1/devices", headers=h, json={"token": tok("bansal"), "app": "shop"})
    assert r.status_code == 201 and "token" not in r.json()
    again = await client.post("/v1/devices", headers=h, json={"token": tok("bansal"), "app": "shop"})
    assert again.status_code == 200 and again.json()["id"] == r.json()["id"]
    # Phone 2 signed in for two shops: the same token belongs to both owners.
    assert (await client.post("/v1/devices", headers=await login(SHARMA_OWNER),
                              json={"token": tok("bansal"), "app": "shop"})).status_code == 201
    assert (await client.post("/v1/devices", headers=h, json={"token": tok("b"), "app": "delivery"})).status_code == 422
    assert (await client.post("/v1/devices", headers=await login(ADMIN),
                              json={"token": tok("adm"), "app": "shop"})).status_code == 403
    assert (await client.post("/v1/devices", headers=h, json={"token": "short", "app": "shop"})).status_code == 422
    # Delete: only your own; a stranger's id or a gone one is also 204, and changes nothing.
    assert (await client.delete(f"/v1/devices/{r.json()['id']}", headers=await login(SHARMA_OWNER))).status_code == 204
    async with sessionmaker()() as s:
        assert len((await s.exec(select(DeviceToken))).all()) == 2
    assert (await client.delete(f"/v1/devices/{r.json()['id']}", headers=h)).status_code == 204
    assert (await client.delete(f"/v1/devices/{uuid.uuid4()}", headers=h)).status_code == 204
    async with sessionmaker()() as s:
        assert len((await s.exec(select(DeviceToken))).all()) == 1


@pytest.mark.db
async def test_a_token_registered_meanwhile_is_a_refresh_not_an_error(seeded, client, login, monkeypatch):
    # Sign-in and FCM's onNewToken can post the same new token together (task 22). Here the second request's
    # look-up misses the row the first one just wrote, so its insert collides: it must answer 200, not 500.
    import sqlalchemy

    import app.api.devices as devices

    h = await login(BANSAL_OWNER)
    first = await client.post("/v1/devices", headers=h, json={"token": tok("race"), "app": "shop"})
    assert first.status_code == 201
    real = devices.select
    misses = iter([True])
    monkeypatch.setattr(devices, "select", lambda *a: real(*a).where(sqlalchemy.false()) if next(misses, False) else real(*a))
    second = await client.post("/v1/devices", headers=h, json={"token": tok("race"), "app": "shop"})
    assert second.status_code == 200 and second.json()["id"] == first.json()["id"]
    async with sessionmaker()() as s:
        assert len((await s.exec(select(DeviceToken).where(DeviceToken.token == tok("race")))).all()) == 1


async def _register(client, login) -> None:
    for phone, name, app in ((BANSAL_OWNER, "bansal", "shop"), (SHARMA_OWNER, "sharma", "shop"),
                             (DRIVER, "driver", "delivery"), (CAFE_HELPER, "cafe", "shop")):
        r = await client.post("/v1/devices", headers=await login(phone), json={"token": tok(name), "app": app})
        assert r.status_code == 201, r.text


@pytest.mark.db
async def test_push_reaches_only_the_addressed_shop(seeded, client, login):
    from tests.live import Live

    await _register(client, login)
    broker = LocalBroker()
    sender = FakeSender(dead={tok("sharma")})
    dispatcher = PushDispatcher(broker, sender)
    from app.main import app
    saved_publish = app.state.publish
    app.state.publish = broker.publish
    lv = Live(app, broker, 0, client)
    run = asyncio.create_task(dispatcher.run())
    try:
        route, delivery = f"route:{ROUTE_ID}", f"delivery:{ROUTE_ID}"
        # An offer for Bansal: only Bansal's phone, ids and a deep link only.
        [ev] = await lv.emit([EventDraft("request.created", "request", "req-1", [route, f"shop:{BANSAL}"],
                                         {"shop_id": str(BANSAL), "qty": 4, "rate": 0.4, "mrp_paise": 28500})])
        await _settle(sender, 1)
        [p] = sender.sent
        assert p.token == tok("bansal") and set(p.data) == ALLOWED_DATA
        assert p.data["deep_link"] == f"stockbridge://shop/{BANSAL}/requests/req-1"
        async with sessionmaker()() as s:  # addressed to the recipient login, so another login on the phone drops it
            bansal_owner = (await s.exec(select(AppUser).where(AppUser.phone == BANSAL_OWNER))).one()
        assert p.data["user_id"] == str(bansal_owner.id)
        assert p.data["seq"] == str(ev.seq) and all(isinstance(v, str) for v in p.data.values())

        # A socket-only type: no push.
        await lv.emit([EventDraft("stock.changed", "lot", "l", [route, f"shop:{BANSAL}"], {"shop_id": str(BANSAL)})])
        # A route change: the driver and the shops with a stop; never the café helper or the office.
        sender.sent.clear()
        plan = {"plan_id": "p", "version": 2, "stops": [{"shop_id": str(SHARMA)}, {"shop_id": str(BANSAL)}]}
        await lv.emit([EventDraft("route.updated", "route_plan", "p", [route, delivery, f"shop:{SHARMA}",
                                                                        f"shop:{BANSAL}"], plan, 2)])
        await _settle(sender, 3)
        by_token = {p.token: p for p in sender.sent}
        assert set(by_token) == {tok("driver"), tok("sharma"), tok("bansal")}
        assert by_token[tok("driver")].data["deep_link"] == f"stockbridge://delivery/route/{ROUTE_ID}"
        assert "shop_id" not in by_token[tok("driver")].data
        assert by_token[tok("bansal")].collapse_key == f"route-{ROUTE_ID}"
        # FCM said Sharma's token is dead: it is deleted.
        await asyncio.sleep(0.2)
        async with sessionmaker()() as s:
            assert tok("sharma") not in {t.token for t in (await s.exec(select(DeviceToken))).all()}

        # A disabled owner and a JanAI Café helper (Dhillon is one of its shops) get nothing. The driver's push
        # after them is the marker: the dispatcher works in order, so once it arrives the others were handled.
        sender.sent.clear()
        async with sessionmaker()() as s:
            owner = (await s.exec(select(AppUser).where(AppUser.phone == BANSAL_OWNER))).one()
            owner.disabled_at = owner.created_at
            await s.commit()
        await lv.emit([EventDraft(EventType.sale_needs_answer, "sale", "s1", [route, f"shop:{BANSAL}"],
                                  {"shop_id": str(BANSAL)})])
        await lv.emit([EventDraft(EventType.request_created, "request", "r2", [route, f"shop:{DHILLON}"],
                                  {"shop_id": str(DHILLON)})])
        await lv.emit([EventDraft(EventType.route_updated, "route_plan", "p", [route, delivery], plan, 3)])
        await _settle(sender, 1)
        assert [p.token for p in sender.sent] == [tok("driver")]
    finally:
        dispatcher.close()
        run.cancel()
        app.state.publish = saved_publish


@pytest.mark.db
async def test_tokens_survive_a_demo_reset(seeded, client, login):
    await _register(client, login)
    async with sessionmaker()() as s:
        before = {t.id for t in (await s.exec(select(DeviceToken))).all()}
    r = await client.post("/v1/demo/reset?today=2026-12-12", headers=await login(ADMIN))
    assert r.status_code == 200
    async with sessionmaker()() as s:
        after = {t.id for t in (await s.exec(select(DeviceToken))).all()}
    assert len(before) == 4 and after == before   # same ids, so DELETE /v1/devices/{id} still signs a phone out
    assert (await client.post("/v1/devices", headers=await login(ACCOUNTANT),
                              json={"token": tok("acc"), "app": "shop"})).status_code == 403


async def _settle(sender: FakeSender, n: int) -> None:
    async with asyncio.timeout(3):
        while len(sender.sent) < n:
            await asyncio.sleep(0.02)
    await asyncio.sleep(0.1)
    assert len(sender.sent) == n, [p.token for p in sender.sent]


def test_reschedule_questions_are_pushed_now_the_shop_app_shows_them():
    """Task 24: the shop app has a Yes/No card for a new-van-day question, so it is pushed like an offer. A kind the
    app can't show is still held back."""
    from app.realtime.push import pushable

    def rec(kind: str | None, type_: str = "request.created") -> dict:
        return {"type": type_, "payload": {"kind": kind} if kind else {}}

    assert pushable(rec("give")) and pushable(rec("take")) and pushable(rec(None))
    assert pushable(rec("reschedule"))
    assert not pushable(rec("brand_new_kind"))
    assert pushable(rec("brand_new_kind", "route.updated"))
