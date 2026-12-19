"""p68: a shop owner offers near-expiry stock to other shops; the agent plans it on its next run."""
from __future__ import annotations

import uuid

import pytest

from app.agent.service import with_offers
from app.seed.load import sid
from tests import agent_helpers as h
from tests.demo_ids import BANSAL, BANSAL_OWNER, SHARMA, SHARMA_OWNER
from twin.twin import Lot, Policy, RouteTwin, Shop

MAGGI_LOT = sid("lot", "L13")  # Maggi 14 at Sharma, 8 packs, sells in time on its own


def _twin(rate: float) -> RouteTwin:
    return RouteTwin(route_name="r", depot=(0.0, 0.0), shops={"a": Shop("a", "A", 0, 0, 5000)},
                     policy=Policy(), rates={("a", "maggi_14"): rate},
                     lots=[Lot("L1", "a", "maggi_14", "B1", 10, 40, reserved_qty=2)])


def test_an_offer_adds_a_lot_that_sells_in_time_with_the_owners_units():
    t = _twin(1.0)
    assert t.at_risk() == []
    got = with_offers(t, [], {"L1": 5})
    assert len(got) == 1 and got[0]["unsold"] == 5 and got[0]["owner_offered"] and got[0]["mode"] == "take_back"
    assert with_offers(t, [], {"L1": 50})[0]["unsold"] == 8  # never more than is free (10 - 2 reserved)


def test_an_offer_never_lowers_what_the_twin_already_moves_and_skips_lots_too_close_to_expiry():
    t = _twin(0.0)
    risk = t.at_risk()
    assert with_offers(t, risk, {"L1": 3})[0]["unsold"] == risk[0]["unsold"]
    t.lots[0].expiry_day = 3
    assert with_offers(t, [], {"L1": 5}) == []
    assert with_offers(t, [], {}) == []


def test_an_offer_never_grows_a_brand_claim():
    # A lot already headed for a refund claim can't be moved; the owner's offer leaves the claim as it is.
    t = _twin(0.0)
    claim = [{"lot_id": "L1", "unsold": 2, "value_at_risk": 20, "mode": "claim"}]
    assert with_offers(t, claim, {"L1": 8})[0]["unsold"] == 2


@pytest.mark.db
async def test_owner_offers_a_lot_and_the_agent_plans_it(seeded, client, login):
    owner = await login(SHARMA_OWNER)
    url = f"/v1/shops/{SHARMA}/lots/{MAGGI_LOT}/offer"
    assert (await client.post(url, headers=owner, json={"qty": 999})).status_code == 422
    r = await client.post(url, headers=owner, json={"qty": 6})
    assert r.status_code == 200, r.text
    assert r.json()["offered_qty"] == 6
    stock = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=owner)).json()
    lot = next(ln for it in stock["items"] for ln in it["lots"] if ln["lot_id"] == str(MAGGI_LOT))
    assert lot["offered_qty"] == 6
    mem = (await client.get(f"/v1/shops/{SHARMA}/memory", headers=owner)).json()["items"]
    assert all(m["kind"] != "offer" for m in mem)  # older apps know only four kinds
    cid = await h.start(client, login)
    risk = (await h.cycle(cid)).at_risk
    row = next(r for r in risk if r["lot_id"] == str(MAGGI_LOT))
    assert row["unsold"] == 6 and row.get("owner_offered") is True
    # Withdraw: gone from the stock view.
    assert (await client.post(url, headers=owner, json={"qty": 0})).json()["offered_qty"] == 0
    stock = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=owner)).json()
    lot = next(ln for it in stock["items"] for ln in it["lots"] if ln["lot_id"] == str(MAGGI_LOT))
    assert lot["offered_qty"] is None


@pytest.mark.db
async def test_only_the_lots_own_owner_can_offer_it(seeded, client, login):
    other = await login(BANSAL_OWNER)
    r = await client.post(f"/v1/shops/{SHARMA}/lots/{MAGGI_LOT}/offer", headers=other, json={"qty": 1})
    assert r.status_code == 404
    r = await client.post(f"/v1/shops/{BANSAL}/lots/{MAGGI_LOT}/offer", headers=other, json={"qty": 1})
    assert r.status_code == 404
    r = await client.post(f"/v1/shops/{SHARMA}/lots/{uuid.uuid4()}/offer", headers=await login(SHARMA_OWNER),
                          json={"qty": 1})
    assert r.status_code == 404


@pytest.mark.db
async def test_before_migration_0015_an_offer_is_refused_and_the_stock_view_still_works(seeded, client, login):
    """A server deployed without running migration 0015 must not break the demo: the offer says it isn't on yet."""
    from sqlalchemy import text

    from app.db import sessionmaker

    old = "kind IN ('decline', 'cap', 'answer_time', 'channel')"
    new = "kind IN ('decline', 'cap', 'answer_time', 'channel', 'offer')"

    async def constraint(cond: str) -> None:
        async with sessionmaker()() as s:
            await s.exec(text("ALTER TABLE shop_memory DROP CONSTRAINT ck_shop_memory_kind_valid"))
            await s.exec(text(f"ALTER TABLE shop_memory ADD CONSTRAINT ck_shop_memory_kind_valid CHECK ({cond})"))
            await s.commit()

    await constraint(old)
    try:
        owner = await login(SHARMA_OWNER)
        r = await client.post(f"/v1/shops/{SHARMA}/lots/{MAGGI_LOT}/offer", headers=owner, json={"qty": 2})
        assert r.status_code == 409 and r.json()["code"] == "not_available", r.text
        assert (await client.get(f"/v1/shops/{SHARMA}/stock", headers=owner)).status_code == 200
    finally:
        await constraint(new)


@pytest.mark.db
async def test_a_batch_too_close_to_expiry_to_move_is_refused(seeded, client, login):
    from datetime import date, timedelta

    from app.db import sessionmaker
    from app.models.tables import Batch
    from app.models.tables import Lot as LotRow

    async with sessionmaker()() as s:
        row = await s.get(LotRow, MAGGI_LOT)
        batch = await s.get(Batch, row.batch_id)
        stock = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=await login(SHARMA_OWNER))).json()
        today = date.fromisoformat(stock["today"])
        batch.expiry_on = today + timedelta(days=5)  # the van comes in 2 days, and a receiver needs 7 to sell it
        await s.commit()
    r = await client.post(f"/v1/shops/{SHARMA}/lots/{MAGGI_LOT}/offer", headers=await login(SHARMA_OWNER),
                          json={"qty": 2})
    assert r.status_code == 422 and r.json()["code"] == "too_close_to_expiry"
    assert stock["offer_min_days"] == stock["lead_days"] + 7
