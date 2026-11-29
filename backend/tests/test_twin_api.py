"""GET /v1/routes/{id}/twin (prompt 27, ADR-019): the dashboard's twin matches the agent's, and the accountant and
shops never see selling rates."""
import pytest

from tests.demo_ids import ACCOUNTANT, ADMIN, ROUTE_ID, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db


async def test_admin_twin_tells_the_story(seeded, client, login):
    r = await client.get(f"/v1/routes/{ROUTE_ID}/twin", headers=await login(ADMIN))
    assert r.status_code == 200, r.text
    t = r.json()
    assert t["rates_shown"] is True
    assert t["value_at_risk_paise"] == 501800  # ₹5,018, the number in DEMO_SCRIPT (synthetic)
    risky = sorted((lt["item_id"], lt["risk"]) for lt in t["lots"] if lt["risk"])
    assert len(risky) == 5 and ("bread_400", "claim") in risky
    assert any(c["running_out"] for c in t["cells"])
    assert t["daily"] and all(d["day"] <= t["today"] for d in t["daily"])
    assert all(set(d) == {"shop_id", "item_id", "day", "qty"} for d in t["daily"])  # item totals, never bill lines


async def test_accountant_gets_stock_without_rates(seeded, client, login):
    t = (await client.get(f"/v1/routes/{ROUTE_ID}/twin", headers=await login(ACCOUNTANT))).json()
    assert t["rates_shown"] is False and t["daily"] == [] and t["value_at_risk_paise"] == 0
    assert all(c["rate_per_day"] is None and c["days_of_cover"] is None for c in t["cells"])
    assert all(lt["unsold_before_expiry"] is None and lt["risk"] is None for lt in t["lots"])
    assert any(lt["shop_id"] == str(SHARMA) for lt in t["lots"])


async def test_shop_owner_cannot_read_the_twin(seeded, client, login):
    r = await client.get(f"/v1/routes/{ROUTE_ID}/twin", headers=await login(SHARMA_OWNER))
    assert r.status_code == 404
