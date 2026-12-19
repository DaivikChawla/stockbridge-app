"""Every write accepts an Idempotency-Key; a retry gets the first response and changes nothing (prompt 13).

The Android outbox resends a sale, an answer, a count or a confirm until it gets a response; a lost response
must never make the change twice.
"""
from __future__ import annotations

import asyncio
import uuid
from datetime import UTC, datetime

import pytest
from sqlalchemy import func
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AppUser, Batch, CatalogueItem, Consent, DeviceToken, Event, IdempotencyRecord, Shop
from tests.demo_ids import ADMIN, BANSAL, BANSAL_OWNER, ROUTE_ID, SHARMA, SHARMA_LOT, SHARMA_OWNER

NO_KEY = {("post", "/v1/auth/otp/request"), ("post", "/v1/auth/otp/verify"),  # signed-out: no actor to key on
          ("post", "/v1/requests/{request_id}/ask"),  # a question changes no data: asking again asks again
          ("post", "/v1/routes/{route_id}/what-if"),  # a dry run: writes nothing
          ("post", "/v1/counter/{shop_id}/parse"),  # Manual's spoken items read back: writes nothing
          ("post", "/v1/shops/{shop_id}/khata/parse"),  # a spoken khata line read back: writes nothing
          ("post", "/v1/shops/{shop_id}/stock-intake/workbook"),  # parses a draft without writing stock
          ("post", "/v1/shops/{shop_id}/stock-intake/voice/parse"),  # a voice note read back: writes nothing
          ("post", "/v1/shops/{shop_id}/stock-intake/bill-photo/parse"),  # bill text read back: writes nothing
          ("post", "/v1/shops/{shop_id}/stock-intake/bill-photo/pack-date"),  # pack date read back: writes nothing
          ("post", "/v1/shops/{shop_id}/stock-intake/bill-photo/image"),  # image extraction: writes nothing
          ("post", "/v1/inbound/whatsapp/bill"), ("post", "/v1/inbound/whatsapp/help"),
          ("post", "/v1/inbound/whatsapp/action")}  # inbound bridge routes: deduped by message_id


def test_every_write_endpoint_takes_the_key():
    from app.main import app

    missing = []
    for path, ops in app.openapi()["paths"].items():
        for method, op in ops.items():
            if method not in ("post", "put", "patch", "delete") or not path.startswith("/v1/") \
                    or (method, path) in NO_KEY:
                continue
            names = {p["name"] for p in op.get("parameters", []) if p["in"] == "header"}
            if "Idempotency-Key" not in names:
                missing.append(f"{method.upper()} {path}")
    assert missing == []


def _now() -> str:
    return datetime.now(UTC).isoformat()


async def _count(model, *where) -> int:
    async with sessionmaker()() as s:
        q = select(func.count()).select_from(model)
        for w in where:
            q = q.where(w)
        return (await s.exec(q)).one()


async def _user_id(phone: str) -> uuid.UUID:
    async with sessionmaker()() as s:
        return (await s.exec(select(AppUser.id).where(AppUser.phone == phone))).one()


async def _retry(client, method: str, path: str, h: dict, body=None, *, other=None):
    """Send twice with one key; the second is a replay. Then the same key with another body → 422."""
    key = str(uuid.uuid4())
    hk = {**h, "Idempotency-Key": key}
    kw = {} if body is None else {"json": body}
    first = await client.request(method, path, headers=hk, **kw)
    assert first.status_code < 300, (path, first.status_code, first.text)
    second = await client.request(method, path, headers=hk, **kw)
    assert second.status_code == first.status_code, path
    assert second.headers.get("idempotent-replayed") == "true", path
    if first.status_code != 204:
        assert second.json() == first.json(), path
    if other is not None:
        bad = await client.request(method, path, headers=hk, json=other)
        assert bad.status_code == 422 and bad.json()["code"] == "idempotency_mismatch", path
    return first


@pytest.mark.db
async def test_retries_of_every_write_happen_once(seeded, client, login):
    admin = await login(ADMIN)
    owner = await login(SHARMA_OWNER)

    pol = (await client.get("/v1/distributor", headers=admin)).json()["policy"]
    await _retry(client, "PATCH", "/v1/distributor", admin, {"policy": {**pol, "min_sell_days": 9}},
                 other={"policy": {**pol, "min_sell_days": 8}})

    shops = await _count(Shop)
    shop = {"route_id": str(ROUTE_ID), "name": "Bedi Provision Store", "shop_type": "provision store",
            "address": "Jayanagar 9th Block, Bengaluru", "lat": 12.921, "lng": 77.594}
    r = await _retry(client, "POST", "/v1/shops", admin, shop, other={**shop, "name": "Other"})
    assert await _count(Shop) == shops + 1
    await _retry(client, "PATCH", f"/v1/shops/{r.json()['id']}", admin, {"name": "Bedi Store"})

    users = await _count(AppUser)
    u = await _retry(client, "POST", "/v1/users", admin, {"phone": "+919000000301", "name": "Helper", "role": "helper",
                                                          "shop_ids": [str(SHARMA)]})
    assert await _count(AppUser) == users + 1
    await _retry(client, "PATCH", f"/v1/users/{u.json()['id']}", admin, {"locale": "hi"})

    item = {"id": "test_only_biscuit_1", "name": "Parle-G", "pack": "65 g", "category": "biscuits", "mrp_paise": 1000,
            "unit_cost_paise": 850, "shelf_life_days": 180}
    await _retry(client, "POST", "/v1/catalogue/items", admin, item)
    assert await _count(CatalogueItem, CatalogueItem.id == "test_only_biscuit_1") == 1
    await _retry(client, "PATCH", "/v1/catalogue/items/test_only_biscuit_1", admin, {"mrp_paise": 1100})
    batches = await _count(Batch)
    await _retry(client, "POST", "/v1/batches", admin, {"item_id": "test_only_biscuit_1", "batch_code": "PG1",
                                                        "expiry_on": "2027-06-30"})
    assert await _count(Batch) == batches + 1

    live = [c for c in (await client.get(f"/v1/shops/{SHARMA}/consents", headers=owner)).json() if c["live"]]
    mic = next(c for c in live if c["kind"] == "microphone")
    before = await _count(Event)
    await _retry(client, "POST", f"/v1/consents/{mic['id']}/revoke", owner)
    assert await _count(Event) == before + 1                     # one consent.changed, not two
    g = await _retry(client, "POST", f"/v1/shops/{SHARMA}/consents", owner,
                     {"kind": "microphone", "text_version": "mic-v2", "locale": "hi"})
    assert g.status_code == 201
    assert await _count(Consent, Consent.shop_id == SHARMA, Consent.kind == "microphone") == 2
    # Granting a live kind answers 200; its replay is 200 too (the status the client actually got).
    g2 = await _retry(client, "POST", f"/v1/shops/{SHARMA}/consents", owner,
                      {"kind": "microphone", "text_version": "mic-v2", "locale": "hi"})
    assert g2.status_code == 200 and g2.json()["id"] == g.json()["id"]

    before = await _count(Event)
    c = await _retry(client, "POST", "/v1/stock-counts", owner,
                     {"lot_id": str(SHARMA_LOT), "counted_qty": 4, "observed_at": _now()})
    assert c.status_code == 201 and await _count(Event) == before + 1

    d = await _retry(client, "POST", "/v1/devices", await login(BANSAL_OWNER),
                     {"token": "fcm-token-bansal-" + "x" * 40, "app": "shop"})
    assert await _count(DeviceToken) == 1
    await _retry(client, "DELETE", f"/v1/devices/{d.json()['id']}", await login(BANSAL_OWNER))
    assert await _count(DeviceToken) == 0

    await _retry(client, "POST", "/v1/demo/reset?today=2026-12-12", await login(ADMIN))


@pytest.mark.db
async def test_concurrent_duplicates_run_once(seeded, client, login):
    admin = await login(ADMIN)
    key = str(uuid.uuid4())
    shop = {"route_id": str(ROUTE_ID), "name": "Twin Store", "shop_type": "kirana", "address": "JP Nagar 5th Phase, Bengaluru",
            "lat": 12.905, "lng": 77.578}
    a, b = await asyncio.gather(*(client.post("/v1/shops", headers={**admin, "Idempotency-Key": key}, json=shop)
                                  for _ in range(2)))
    assert a.status_code == b.status_code == 201 and a.json() == b.json()
    assert await _count(Shop, Shop.name == "Twin Store") == 1

    owner = await login(SHARMA_OWNER)
    key = str(uuid.uuid4())
    body = {"lot_id": str(SHARMA_LOT), "counted_qty": 2, "observed_at": _now()}
    before = await _count(Event)
    rs = await asyncio.gather(*(client.post("/v1/stock-counts", headers={**owner, "Idempotency-Key": key}, json=body)
                                for _ in range(3)))
    assert {r.status_code for r in rs} == {201} and len({r.json()["id"] for r in rs}) == 1
    assert await _count(Event) == before + 1


@pytest.mark.db
async def test_keys_are_per_user_and_per_endpoint(seeded, client, login):
    key = str(uuid.uuid4())
    body = {"kind": "microphone", "text_version": "mic-v3", "locale": "hi"}
    a = await client.post(f"/v1/shops/{BANSAL}/consents", headers={**await login(BANSAL_OWNER), "Idempotency-Key": key},
                          json=body)
    b = await client.post(f"/v1/shops/{SHARMA}/consents", headers={**await login(SHARMA_OWNER), "Idempotency-Key": key},
                          json=body)
    assert b.status_code in (200, 201), b.text
    assert "idempotent-replayed" not in b.headers and a.json()["shop_id"] != b.json()["shop_id"]
    assert await _count(IdempotencyRecord) == 2


@pytest.mark.db
async def test_old_keys_and_events_are_purged(seeded, client, login):
    from datetime import timedelta

    from sqlalchemy import update

    from app.realtime.housekeeping import purge_once

    owner = await login(SHARMA_OWNER)
    await client.post("/v1/stock-counts", headers={**owner, "Idempotency-Key": str(uuid.uuid4())},
                      json={"lot_id": str(SHARMA_LOT), "counted_qty": 3, "observed_at": _now()})
    async with sessionmaker()() as s:
        old = datetime.now(UTC) - timedelta(days=31)
        await s.exec(update(IdempotencyRecord).values(created_at=old))
        await s.exec(update(Event).values(occurred_at=old))
        await s.commit()
    assert await purge_once() == (1, 1)
    assert await _count(IdempotencyRecord) == 0 and await _count(Event) == 0


@pytest.mark.db
async def test_clash_inside_the_transaction_returns_the_stored_response(seeded, client, login, monkeypatch):
    """The race the early check can't see: both requests pass it, the second loses on the unique key, rolls its
    change back and answers with the first response."""
    from app.api import org
    from app.writes import Idem

    async def no_early_check(p, request, key, digest):
        return Idem(f"{request.method} {request.url.path}", key, digest, p.id, p.distributor_id) if key else None

    monkeypatch.setattr(org, "begin_idempotent", no_early_check)
    h = {**await login(ADMIN), "Idempotency-Key": str(uuid.uuid4())}
    shop = {"route_id": str(ROUTE_ID), "name": "Race Store", "shop_type": "kirana", "address": "JP Nagar 1st Phase",
            "lat": 12.913, "lng": 77.583}
    a = await client.post("/v1/shops", headers=h, json=shop)
    b = await client.post("/v1/shops", headers=h, json=shop)
    assert a.status_code == b.status_code == 201 and a.json() == b.json()
    assert b.headers["idempotent-replayed"] == "true"
    assert await _count(Shop, Shop.name == "Race Store") == 1

    # A create with a natural key: the loser hits the item's own unique key first, and still gets the replay.
    from app.api import stock

    monkeypatch.setattr(stock, "begin_idempotent", no_early_check)
    h = {**await login(ADMIN), "Idempotency-Key": str(uuid.uuid4())}
    item = {"id": "race_item_1", "name": "Race item", "pack": "1 pc", "category": "misc", "mrp_paise": 100,
            "unit_cost_paise": 80, "shelf_life_days": 30}
    a = await client.post("/v1/catalogue/items", headers=h, json=item)
    b = await client.post("/v1/catalogue/items", headers=h, json=item)
    assert a.status_code == b.status_code == 201 and a.json() == b.json()
    assert b.headers["idempotent-replayed"] == "true"
    # Without a key, a duplicate is still a 409.
    assert (await client.post("/v1/catalogue/items", headers=await login(ADMIN), json=item)).status_code == 409


async def test_a_retry_that_waits_on_the_lock_gets_the_stored_answer_not_a_500(seeded, client, login):
    """The rollback before a replay expires the signed-in user; reading its role then failed (task 32)."""
    from tests import agent_helpers as ah

    cid = await ah.start(client, login)
    req = (await ah.pending(cid))[0]
    h = {**await login(await ah.owner_phone_of(req.shop_id)), "Idempotency-Key": str(uuid.uuid4())}
    body = {"accepted_qty": req.qty}
    got = await asyncio.gather(*(client.post(f"/v1/requests/{req.id}/answer", headers=h, json=body) for _ in range(3)))
    assert [r.status_code for r in got] == [200] * 3 and len({r.json()["lot_id"] for r in got}) == 1
    k = {**await login(SHARMA_OWNER), "Idempotency-Key": str(uuid.uuid4())}
    line = {"customer_label": "Sharma ji", "amount_paise": 12000, "source": "tap"}
    got = await asyncio.gather(*(client.post(f"/v1/shops/{SHARMA}/khata", headers=k, json=line) for _ in range(3)))
    assert all(r.status_code == 201 for r in got), [r.text for r in got]
    assert len({r.json()["id"] for r in got}) == 1
