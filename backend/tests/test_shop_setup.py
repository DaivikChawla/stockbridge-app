"""POST /v1/shops/{id}/setup: the owner or a JanAI Café helper sets the weekly budget while onboarding (prompt 19)."""
import pytest
from sqlmodel import select

from app.models.tables import AuditEvent
from tests.demo_ids import ADMIN, CAFE_HELPER, DHILLON, GOYAL, ROUTE_ID, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db

NEW_OWNER = "+919000000301"
NEW_HELPER = "+919000000302"


async def _audits(action: str) -> list[AuditEvent]:
    from app.db import sessionmaker

    async with sessionmaker()() as s:
        return list((await s.exec(select(AuditEvent).where(AuditEvent.action == action))).all())


async def _new_shop(client, login) -> tuple[str, dict, dict]:
    """A shop the distributor just created, with its owner and a café helper assigned: not onboarded yet."""
    admin = await login(ADMIN)
    shop = (await client.post("/v1/shops", headers=admin, json={
        "route_id": str(ROUTE_ID), "name": "Vinayaka Stores", "shop_type": "kirana",
        "address": "JP Nagar 2nd Phase, Bengaluru", "lat": 12.91, "lng": 77.59})).json()
    for phone, name, role, org in ((NEW_OWNER, "Ramesh K", "shop_owner", None),
                                   (NEW_HELPER, "Kavya R", "helper", "JanAI Café, JP Nagar")):
        r = await client.post("/v1/users", headers=admin, json={
            "phone": phone, "name": name, "role": role, "helper_org": org, "locale": "en", "shop_ids": [shop["id"]]})
        assert r.status_code == 201, r.text
    return shop["id"], await login(NEW_HELPER), await login(NEW_OWNER)


async def test_helper_onboards_a_new_shop(seeded, client, login):
    shop_id, helper, owner = await _new_shop(client, login)
    body = {"weekly_budget_paise": 450000}
    # No data_use consent yet: nothing is set.
    r = await client.post(f"/v1/shops/{shop_id}/setup", headers=helper, json=body)
    assert r.status_code == 409 and r.json()["code"] == "consent_required"
    assert (await client.post(f"/v1/shops/{shop_id}/consents", headers=helper,
                              json={"kind": "data_use", "text_version": "data-v1", "locale": "en"})).status_code == 201
    r = await client.post(f"/v1/shops/{shop_id}/setup", headers=helper, json=body)
    assert r.status_code == 200, r.text
    out = r.json()
    assert out["weekly_budget_paise"] == 450000 and out["onboarded_at"] is not None
    # Single use: after hand-off the helper can't change it; the owner can, and the first date stays.
    again = await client.post(f"/v1/shops/{shop_id}/setup", headers=helper, json={"weekly_budget_paise": 900000})
    assert again.status_code == 403
    later = await client.post(f"/v1/shops/{shop_id}/setup", headers=owner, json={"weekly_budget_paise": 500000})
    assert later.status_code == 200 and later.json()["onboarded_at"] == out["onboarded_at"]
    acts = await _audits("shop.setup")
    assert [a.detail["first"] for a in acts] == [True, False]
    assert [a.detail["assisted"] for a in acts] == [True, False]


async def test_helper_cannot_change_a_shop_someone_else_set_up(seeded, client, login):
    shop_id, helper, owner = await _new_shop(client, login)
    await client.post(f"/v1/shops/{shop_id}/consents", headers=owner,
                      json={"kind": "data_use", "text_version": "data-v1", "locale": "en"})
    assert (await client.post(f"/v1/shops/{shop_id}/setup", headers=owner,
                              json={"weekly_budget_paise": 300000})).status_code == 200
    r = await client.post(f"/v1/shops/{shop_id}/setup", headers=helper, json={"weekly_budget_paise": 900000})
    assert r.status_code == 403


async def test_helper_idempotent_retry_and_onboarded_seed_shops(seeded, client, login):
    shop_id, helper, owner = await _new_shop(client, login)
    await client.post(f"/v1/shops/{shop_id}/consents", headers=helper,
                      json={"kind": "data_use", "text_version": "data-v1", "locale": "en"})
    h = {**helper, "Idempotency-Key": "0b7a3c1e-5f0e-4c47-9a57-3f1b2b9b0e11"}
    first = await client.post(f"/v1/shops/{shop_id}/setup", headers=h, json={"weekly_budget_paise": 450000})
    retry = await client.post(f"/v1/shops/{shop_id}/setup", headers=h, json={"weekly_budget_paise": 450000})
    assert first.status_code == retry.status_code == 200 and first.json() == retry.json()
    # The seeded café shops were onboarded a month ago: the helper can no longer change them.
    seed_helper = await login(CAFE_HELPER)
    for shop in (DHILLON, GOYAL):
        assert (await client.post(f"/v1/shops/{shop}/setup", headers=seed_helper,
                                  json={"weekly_budget_paise": 450000})).status_code == 403


async def test_plain_helper_cannot_record_consent(seeded, client, login):
    admin = await login(ADMIN)
    assert (await client.post("/v1/users", headers=admin, json={
        "phone": "+919000000303", "name": "Counter boy", "role": "helper", "locale": "en",
        "shop_ids": [str(SHARMA)]})).status_code == 201
    r = await client.post(f"/v1/shops/{SHARMA}/consents", headers=await login("+919000000303"),
                          json={"kind": "microphone", "text_version": "mic-v1", "locale": "en"})
    assert r.status_code == 403


async def test_setup_permissions_and_validation(seeded, client, login):
    body = {"weekly_budget_paise": 100000}
    # Office roles have PATCH /shops; this route is for the shop's own people.
    assert (await client.post(f"/v1/shops/{SHARMA}/setup", headers=await login(ADMIN), json=body)).status_code == 403
    # A café helper sees only assigned shops.
    assert (await client.post(f"/v1/shops/{SHARMA}/setup", headers=await login(CAFE_HELPER), json=body)
            ).status_code == 404
    h = await login(SHARMA_OWNER)
    assert (await client.post(f"/v1/shops/{SHARMA}/setup", headers=h, json={"weekly_budget_paise": -1})
            ).status_code == 422
    assert (await client.post(f"/v1/shops/{SHARMA}/setup", headers=h, json={})).status_code == 422
    r = await client.post(f"/v1/shops/{SHARMA}/setup", headers=h, json=body)
    assert r.status_code == 200 and r.json()["weekly_budget_paise"] == 100000


async def test_concurrent_setup_retries_both_get_the_first_answer(seeded, client, login):
    import asyncio

    shop_id, helper, _ = await _new_shop(client, login)
    await client.post(f"/v1/shops/{shop_id}/consents", headers=helper,
                      json={"kind": "data_use", "text_version": "data-v1", "locale": "en"})
    h = {**helper, "Idempotency-Key": "5d0c7f43-0f6b-4a4e-8b55-6d2b8c1e9a01"}
    body = {"weekly_budget_paise": 450000}
    a, b = await asyncio.gather(client.post(f"/v1/shops/{shop_id}/setup", headers=h, json=body),
                                client.post(f"/v1/shops/{shop_id}/setup", headers=h, json=body))
    assert a.status_code == b.status_code == 200, (a.text, b.text)
    assert a.json() == b.json()


SAMPLE = b"item_id,batch_code,expiry_on,mfg_on,qty\nparle_g_10,JC2611PG,2027-05-20,,48\nmaggi_14,JC2611MG,2027-08-15,,24\n"


async def test_sample_bill_loads_once_per_shop(seeded, client, login):
    shop_id, helper, _ = await _new_shop(client, login)
    files = {"file": ("bill.csv", SAMPLE, "text/csv")}
    first = await client.post(f"/v1/shops/{shop_id}/imports/sample-bill", headers=helper, files=files)
    assert first.status_code == 201, first.text
    assert first.json()["lots_created"] == 2 and first.json()["already_loaded"] is False
    lots = (await client.get(f"/v1/shops/{shop_id}/lots", headers=await login(ADMIN))).json()
    before = sorted(lot["qty"] for lot in lots)
    # Another tap, a new key, even another person: nothing is topped up.
    again = await client.post(f"/v1/shops/{shop_id}/imports/sample-bill", headers=await login(ADMIN), files=files)
    assert again.status_code == 201 and again.json()["already_loaded"] is True and again.json()["rows"] == 0
    lots = (await client.get(f"/v1/shops/{shop_id}/lots", headers=await login(ADMIN))).json()
    assert sorted(lot["qty"] for lot in lots) == before
    acts = await _audits("import.sample_bill")
    assert len(acts) == 1 and acts[0].detail["simulated"] is True


async def test_sample_bill_is_demo_only(seeded, client, login, monkeypatch):
    from app.config import get_settings

    shop_id, helper, _ = await _new_shop(client, login)
    monkeypatch.setattr(get_settings(), "demo_mode", False)
    r = await client.post(f"/v1/shops/{shop_id}/imports/sample-bill", headers=helper,
                          files={"file": ("bill.csv", SAMPLE, "text/csv")})
    assert r.status_code == 404
