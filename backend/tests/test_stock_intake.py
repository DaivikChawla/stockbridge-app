"""The owner can receive stock once, without changing the counter catalogue or sharing costs."""
import asyncio
import uuid

import pytest
from sqlmodel import select

from app.config import get_settings
from app.db import sessionmaker
from app.models.tables import CatalogueItem, Event, IdempotencyRecord, StockReceipt
from tests.demo_ids import ADMIN, DHILLON, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db

PATH = f"/v1/shops/{SHARMA}/stock-intake"
RECEIPT = {"item_id": "lays_10", "batch_code": "Intake-01", "expiry_on": "2027-03-01",
           "qty": 12, "mrp_paise": 1000, "purchase_cost_paise": 790}


@pytest.fixture
def enabled(monkeypatch):
    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", True)


async def test_stock_intake_is_off_by_default_and_owner_scoped(client, login, seeded, monkeypatch):
    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", False)
    headers = {**await login(SHARMA_OWNER), "Idempotency-Key": str(uuid.uuid4())}
    assert (await client.get(PATH, headers=headers)).status_code == 404
    assert (await client.post(PATH, headers=headers, json=RECEIPT)).status_code == 404
    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", True)
    assert (await client.get(PATH, headers=headers)).status_code == 204
    assert (await client.post(f"/v1/shops/{DHILLON}/stock-intake", headers=headers, json=RECEIPT)).status_code == 404
    admin = {**await login(ADMIN), "Idempotency-Key": str(uuid.uuid4())}
    assert (await client.post(PATH, headers=admin, json=RECEIPT)).status_code == 403
    async with sessionmaker()() as s:
        assert (await s.exec(select(StockReceipt))).first() is None


async def test_receive_and_replay_without_changing_catalogue_or_leaking_cost(client, login, seeded, enabled):
    auth = await login(SHARMA_OWNER)
    headers = {**auth, "Idempotency-Key": str(uuid.uuid4())}
    initial = {i["id"]: i for i in (await client.get("/v1/catalogue/items", headers=await login(ADMIN))).json()}
    first, retry = await asyncio.gather(*(
        client.post(PATH, headers=headers, json=RECEIPT) for _ in range(2)
    ))
    assert first.status_code == retry.status_code == 201, first.text
    assert first.json() == retry.json()
    async with sessionmaker()() as s:
        records = (await s.exec(select(IdempotencyRecord).where(
            IdempotencyRecord.key == uuid.UUID(headers["Idempotency-Key"])))).all()
        for record in records:
            await s.delete(record)
        await s.commit()
    assert (await client.post(PATH, headers=headers, json=RECEIPT)).json() == first.json()
    assert (await client.post(PATH, headers=headers, json={**RECEIPT, "qty": 6})).status_code == 422

    second = await client.post(PATH, headers={**auth, "Idempotency-Key": str(uuid.uuid4())},
                               json={**RECEIPT, "qty": 4, "purchase_cost_paise": 820})
    assert second.status_code == 201, second.text
    lot_id = first.json()["lot_id"]
    assert second.json()["lot_id"] == lot_id
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=auth)).json()
    lot = next(lot for lot in lots if lot["id"] == lot_id)
    assert lot["qty"] == 16
    assert lot["reserved_qty"] == 0
    assert "purchase_cost_paise" not in lot
    async with sessionmaker()() as s:
        receipts = (await s.exec(select(StockReceipt))).all()
        assert sorted((r.qty, r.purchase_cost_paise) for r in receipts) == [(4, 820), (12, 790)]
        catalogue = (await s.exec(select(CatalogueItem).where(CatalogueItem.id == "lays_10"))).one()
        assert catalogue.unit_cost_paise == initial["lays_10"]["unit_cost_paise"]
        events = (await s.exec(select(Event).where(Event.entity_id == lot_id))).all()
        assert len(events) == 2
        assert all("purchase_cost_paise" not in e.payload for e in events)


async def test_wrong_mrp_expired_or_conflicting_expiry_cannot_change_stock(client, login, seeded, enabled):
    headers = await login(SHARMA_OWNER)

    async def receive(**edit):
        return await client.post(PATH, headers={**headers, "Idempotency-Key": str(uuid.uuid4())},
                                 json={**RECEIPT, **edit})

    assert (await receive(mrp_paise=2000)).json()["code"] == "intake_mrp_mismatch"
    assert (await receive(expiry_on="2026-12-01")).json()["code"] == "intake_expired"
    result = await receive()
    assert result.status_code == 201, result.text
    assert (await receive(expiry_on="2027-04-01")).json()["code"] == "intake_expiry_mismatch"
    async with sessionmaker()() as s:
        assert len((await s.exec(select(StockReceipt))).all()) == 1
