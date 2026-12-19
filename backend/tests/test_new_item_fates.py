"""p87: stock a shop has only just taken in gets no expiry prediction until it has a week of its own sales."""
import uuid
from datetime import date, timedelta

import pytest

from app.api.shopview import lot_fate
from app.config import get_settings
from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import Sale, SaleLine
from app.seed.load import DISTRIBUTOR_ID, sid
from tests.demo_ids import BANSAL, BANSAL_OWNER, ROUTE_ID, SHARMA, SHARMA_OWNER
from twin.store import load_twin
from twin.twin import Lot, Policy, RouteTwin, Shop

pytestmark = pytest.mark.db

BUTTER = "amul_butter_100"  # in the live catalogue, not stocked at Manjunatha (Bansal) by the seed


@pytest.fixture
def enabled(monkeypatch):
    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", True)


async def _today(client, headers) -> date:
    return date.fromisoformat((await client.get(f"/v1/shops/{BANSAL}/stock", headers=headers)).json()["today"])


async def _receive(client, headers, expiry: date, batch: str) -> None:
    body = {"item_id": BUTTER, "batch_code": batch, "expiry_on": expiry.isoformat(), "qty": 10, "mrp_paise": 6600,
            "purchase_cost_paise": 5900}
    r = await client.post(f"/v1/shops/{BANSAL}/stock-intake", headers={**headers, "Idempotency-Key": str(uuid.uuid4())},
                          json=body)
    assert r.status_code == 201, r.text


async def _butter(client, headers) -> dict:
    items = (await client.get(f"/v1/shops/{BANSAL}/stock", headers=headers)).json()["items"]
    return next(it for it in items if it["item_id"] == BUTTER)


async def _sale(days_ago: int) -> None:
    async with sessionmaker()() as s:
        sale_id = uuid.uuid4()
        when = utcnow() - timedelta(days=days_ago)
        s.add(Sale(id=sale_id, distributor_id=DISTRIBUTOR_ID, shop_id=BANSAL, mode="manual", status="saved",
                   paid_paise=6600, total_paise=6600, payment_source="simulated_upi", parser="tiles",
                   checksum_result="match", client_created_at=when, idempotency_key=uuid.uuid4(),
                   created_by_user_id=sid("user", "bansal")))
        await s.flush()
        s.add(SaleLine(id=uuid.uuid4(), distributor_id=DISTRIBUTOR_ID, sale_id=sale_id, shop_id=BANSAL, item_id=BUTTER,
                       qty=1, unit_price_paise=6600))
        await s.commit()


async def _agent_lots_at_risk() -> set[tuple[str, str]]:
    async with sessionmaker()() as s:
        twin = await load_twin(s, ROUTE_ID)
    return {(r["shop_id"], r["item_id"]) for r in twin.at_risk()}


async def test_a_new_item_far_from_expiry_shows_no_prediction(client, login, seeded, enabled):
    h = await login(BANSAL_OWNER)
    await _receive(client, h, await _today(client, h) + timedelta(days=200), "NEW-FAR")
    item = await _butter(client, h)
    assert item["fate"] is None and all(ln["fate"] is None for ln in item["lots"])


async def test_a_new_item_near_expiry_shows_no_prediction_and_the_agent_leaves_it(client, login, seeded, enabled):
    h = await login(BANSAL_OWNER)
    await _receive(client, h, await _today(client, h) + timedelta(days=20), "NEW-NEAR")
    item = await _butter(client, h)
    assert item["fate"] is None and all(ln["fate"] is None for ln in item["lots"])
    assert (str(BANSAL), BUTTER) not in await _agent_lots_at_risk()


async def test_an_item_with_under_a_week_of_sales_is_still_new(client, login, seeded, enabled):
    h = await login(BANSAL_OWNER)
    await _receive(client, h, await _today(client, h) + timedelta(days=20), "NEW-SOLD")
    await _sale(days_ago=3)
    assert (await _butter(client, h))["fate"] is None


async def test_an_item_selling_here_for_over_a_week_gets_its_normal_prediction(client, login, seeded, enabled):
    h = await login(BANSAL_OWNER)
    await _receive(client, h, await _today(client, h) + timedelta(days=20), "OLD-SOLD")
    await _sale(days_ago=10)
    assert (await _butter(client, h))["fate"] is not None


async def test_the_demo_shelf_keeps_its_fates(client, login, seeded):
    """Opening stock dates from when the shops joined, so the story's lots are judged exactly as before."""
    items = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=await login(SHARMA_OWNER))).json()["items"]
    fates = {it["item_id"]: it["fate"] for it in items}
    assert fates["horlicks_500"] == "will_expire"  # Sri Sai sells none: the agent moves it to Manjunatha
    assert fates["bread_400"] == "claim"  # two days left: too late to move
    assert all(f is not None for f in fates.values())
    assert (str(SHARMA), "horlicks_500") in await _agent_lots_at_risk()


def _twin(rate: float, expiry: int, new: bool = False) -> RouteTwin:
    return RouteTwin(route_name="r", depot=(0.0, 0.0), shops={"a": Shop("a", "A", 0, 0, 5000)}, policy=Policy(),
                     rates={("a", "maggi_14"): rate}, lots=[Lot("L1", "a", "maggi_14", "B1", 10, expiry, new=new)])


def test_the_twin_leaves_new_lots_out_of_its_risk_list():
    assert len(_twin(0.0, 30).at_risk()) == 1
    assert _twin(0.0, 30, new=True).at_risk() == []


def test_the_stock_tab_calls_nothing_past_the_agents_horizon():
    far = _twin(0.0, 200)
    assert lot_fate(far, far.lots[0], claimed=False) == (None, None)
    near = _twin(0.0, 30)
    assert lot_fate(near, near.lots[0], claimed=False)[0] == "will_expire"
