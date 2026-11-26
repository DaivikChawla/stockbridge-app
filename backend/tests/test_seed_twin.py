"""The demo seed, and the twin loaded from the database matching the prototype's story."""
import pytest
from sqlmodel import func, select

from agent.agent import RouteAgent
from app.models.tables import CatalogueItem, Consent, Lot, Shop
from app.seed import demo_data
from tests.demo_ids import ROUTE_ID

pytestmark = pytest.mark.db


async def _twin():
    from app.db import sessionmaker
    from twin.store import load_twin

    async with sessionmaker()() as s:
        return await load_twin(s, ROUTE_ID)


def _story(twin):
    names = {k: v.name for k, v in twin.shops.items()}
    risk = sorted((names[r["shop_id"]], r["item_id"], r["mode"], r["unsold"], r["value_at_risk"])
                  for r in twin.at_risk())
    reqs = sorted((r.kind, names[r.shop_id], r.item_id, r.qty) for r in RouteAgent(twin).run_cycle())
    return risk, reqs


async def test_seed_counts_and_labels(seeded):
    from app.db import sessionmaker

    assert seeded["shops"] == 10 and seeded["catalogue_items"] >= 40
    async with sessionmaker()() as s:
        items = (await s.exec(select(CatalogueItem))).all()
        assert len(items) == 44
        assert all(i.local_names.get("hi") and i.local_names.get("pa") and i.local_names.get("en") for i in items)
        assert all(i.mrp_paise > 0 and i.unit_cost_paise <= i.mrp_paise for i in items)
        assert (await s.exec(select(func.count()).select_from(Lot))).one() == 24
        assert (await s.exec(select(func.count()).select_from(Consent))).one() == 16
        assert len({sh.name for sh in (await s.exec(select(Shop))).all()}) == 10


async def test_seed_is_repeatable(seeded):
    from app.db import sessionmaker
    from app.seed.load import load_demo
    from tests.conftest import DEMO_TODAY

    async with sessionmaker()() as s:
        again = await load_demo(s, DEMO_TODAY)
        await s.commit()
    assert again == seeded


async def test_db_twin_tells_the_prototype_story(seeded):
    twin = await _twin()
    assert sum(r["value_at_risk"] for r in twin.at_risk()) == 5018  # the number in DEMO_SCRIPT (synthetic)
    assert _story(twin) == _story(demo_data.build())


async def test_persist_lots_writes_back(seeded):
    from app.db import sessionmaker
    from twin.store import load_twin, persist_lots

    async with sessionmaker()() as s:
        twin = await load_twin(s, ROUTE_ID)
        sharma = next(k for k, v in twin.shops.items() if v.name == "Sharma General Store")
        twin.record_sale(sharma, "parle_g_10", 3)
        assert await persist_lots(s, twin) == 1
        await s.commit()
    twin2 = await _twin()
    assert twin2.stock(sharma, "parle_g_10") == 11
