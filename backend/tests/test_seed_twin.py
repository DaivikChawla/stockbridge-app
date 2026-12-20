"""The demo seed, and the twin loaded from the database matching the prototype's story."""
import pytest
from sqlmodel import col, func, select

from agent.agent import RouteAgent
from app.models.tables import CatalogueItem, Consent, Lot, Shop
from app.seed import demo_data
from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import LIVE_EXTRAS
from tests.demo_ids import BANSAL, ROUTE_ID, SHARMA, SHARMA_OWNER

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

    assert seeded["shops"] == 11 and seeded["catalogue_items"] == 31
    async with sessionmaker()() as s:
        items = (await s.exec(select(CatalogueItem))).all()
        live = {i.id: i.mrp_paise for i in items if i.active}
        assert {k: v for k, v in live.items() if k not in LIVE_EXTRAS} == {i.id: i.price * 100 for i in ITEMS}
        assert set(live) - {i.id for i in ITEMS} == LIVE_EXTRAS
        assert any(not i.active for i in items)
        assert all(i.local_names.get("hi") and i.local_names.get("en") and "pa" not in i.local_names for i in items)
        assert all(i.mrp_paise > 0 and i.unit_cost_paise <= i.mrp_paise for i in items)
        assert (await s.exec(select(func.count()).select_from(Lot))).one() == 43  # 24, plus 19 at Sri Sai (p86)
        assert (await s.exec(select(func.count()).select_from(Consent))).one() == 16
        assert len({sh.name for sh in (await s.exec(select(Shop))).all()}) == 11


async def test_seed_is_repeatable(seeded):
    from app.db import sessionmaker
    from app.seed.load import load_demo
    from tests.conftest import DEMO_TODAY

    async with sessionmaker()() as s:
        again = await load_demo(s, DEMO_TODAY)
        await s.commit()
    assert again == seeded


async def test_reset_moves_an_old_patiala_seed_to_bengaluru_in_place(seeded):
    """c2: a database seeded before the move gets the new names under the same ids (no second demo tenant)."""
    from app.db import sessionmaker
    from app.models.tables import AppUser, Distributor, Route
    from app.seed.load import DISTRIBUTOR_ID, ROUTE_NAME, load_demo, sid
    from tests.conftest import DEMO_TODAY
    from tests.demo_ids import SHARMA

    async with sessionmaker()() as s:
        dist, route = await s.get(Distributor, DISTRIBUTOR_ID), await s.get(Route, ROUTE_ID)
        dist.name, dist.city, route.name = "Gupta Distributors (synthetic)", "Patiala", "Patiala Route 4"
        route.depot_lat, route.depot_lng = 30.3398, 76.3869
        shop, admin = await s.get(Shop, SHARMA), await s.get(AppUser, sid("user", "admin"))
        shop.name, shop.address, shop.lat, shop.lng = "Sharma General Store", "Tripuri Town, Patiala", 30.35, 76.4
        admin.name = "Rakesh Gupta"
        await s.commit()
    async with sessionmaker()() as s:
        await load_demo(s, DEMO_TODAY)
        await s.commit()
    async with sessionmaker()() as s:
        assert (await s.exec(select(func.count()).select_from(Distributor))).one() == 1
        dist, route = await s.get(Distributor, DISTRIBUTOR_ID), await s.get(Route, ROUTE_ID)
        assert (dist.name, dist.city, route.name) == ("Nandi Distributors", "Bengaluru", ROUTE_NAME)
        assert 12.89 < route.depot_lat < 12.9 and 77.56 < route.depot_lng < 77.58
        shop = await s.get(Shop, SHARMA)
        assert shop.name == "Sri Sai Super Mart" and shop.address.endswith("Bengaluru") and 12.89 < shop.lat < 12.95
        assert (await s.get(AppUser, sid("user", "admin"))).name == "Nanda Kumar"


async def test_db_twin_tells_the_prototype_story(seeded):
    twin = await _twin()
    assert sum(r["value_at_risk"] for r in twin.at_risk()) == 5018  # the number in DEMO_SCRIPT (synthetic)
    assert _story(twin) == _story(demo_data.build())


async def test_persist_lots_writes_back(seeded):
    from app.db import sessionmaker
    from twin.store import load_twin, persist_lots

    async with sessionmaker()() as s:
        twin = await load_twin(s, ROUTE_ID)
        sharma = next(k for k, v in twin.shops.items() if v.name == "Sri Sai Super Mart")
        twin.record_sale(sharma, "parle_g_10", 3)
        from tests.demo_ids import DISTRIBUTOR_ID
        assert await persist_lots(s, DISTRIBUTOR_ID, twin) == 1
        await s.commit()
    twin2 = await _twin()
    assert twin2.stock(sharma, "parle_g_10") == 11


async def test_shop_without_data_use_consent_is_left_out_of_the_twin(seeded):
    """Refusing data use: the shop's sales are not used for rates and it gets no offers (ARCHITECTURE §8.3)."""
    from app.db import sessionmaker
    from app.models.base import utcnow

    async with sessionmaker()() as s:
        c = (await s.exec(select(Consent).where(Consent.kind == "data_use", Consent.shop_id == BANSAL))).one()
        c.revoked_at = utcnow()
        await s.commit()
    twin = await _twin()
    assert str(BANSAL) not in twin.shops
    assert not any(k[0] == str(BANSAL) for k in twin.rates)
    assert not any(lt.shop_id == str(BANSAL) for lt in twin.lots)
    assert all(r.shop_id != str(BANSAL) for r in RouteAgent(twin).run_cycle())


async def test_the_new_shop_waits_for_the_helper(seeded, client, login):
    """Beat F8 (task 31): one helper-scoped shop is not set up yet, has no consents, and stays out of the twin."""
    from app.seed.load import CAFE_HELPER_SHOPS, NEW_SHOPS
    from tests.demo_ids import CAFE_HELPER, NAYAK

    assert [k for k, *_ in NEW_SHOPS] == ["nayak"] and "nayak" in CAFE_HELPER_SHOPS
    h = await login(CAFE_HELPER)
    shop = (await client.get(f"/v1/shops/{NAYAK}", headers=h)).json()
    assert shop["onboarded_at"] is None
    from app.db import sessionmaker
    async with sessionmaker()() as s:
        assert (await s.exec(select(func.count()).select_from(Consent).where(Consent.shop_id == NAYAK))).one() == 0
    twin = await _twin()
    assert "nayak" not in twin.shops and str(NAYAK) not in twin.shops


async def test_sri_sai_stocks_every_live_item_without_changing_the_story(seeded, client, login):
    """p86: the demo counter shop lists all 31 live items on its Stock tab, and none of the new lots is at risk."""
    from app.seed.catalogue import ITEMS
    from app.seed.catalogue_extra import LIVE_EXTRAS
    from app.seed.load import EXTRA_LOTS

    h = await login(SHARMA_OWNER)
    stock = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=h)).json()
    assert {it["item_id"] for it in stock["items"]} == {i.id for i in ITEMS} | LIVE_EXTRAS
    new = {item for _, shop, item, *_ in EXTRA_LOTS if shop == "sharma"}
    assert len(new) == 19
    for it in stock["items"]:
        if it["item_id"] in new:
            assert all(ln["days_to_expiry"] > 90 for ln in it["lots"])
            assert it["fate"] not in ("will_expire", "claim")


async def test_demo_reset_opens_sri_sais_khata(db):
    """p112: the demo reset (with_books) gives Sri Sai a lived-in khata; nothing else in the seed changes."""
    from app.api.shopbooks import khata_book
    from app.db import sessionmaker
    from app.models.tables import KhataEntry
    from app.seed.load import DEMO_KHATA, DEMO_PAST_ORDERS, load_demo
    from tests.conftest import DEMO_TODAY

    async with sessionmaker()() as s:
        plain = await load_demo(s, DEMO_TODAY)
        counts = await load_demo(s, DEMO_TODAY, with_books=True)
        await s.commit()
    assert counts == {**plain, "khata_entries": len(DEMO_KHATA), "past_orders": len(DEMO_PAST_ORDERS)}
    async with sessionmaker()() as s:
        rows = (await s.exec(select(KhataEntry).order_by(col(KhataEntry.noted_at).desc()))).all()
    assert {r.shop_id for r in rows} == {SHARMA} and all(r.sale_id is None for r in rows)
    book = khata_book(list(rows))
    assert {b.customer_label: b.balance_paise for b in book.balances} == {
        "Fathima": 25000, "Lakshmi akka": 18500, "Raju, auto stand": 18000, "Venkatesh sir": 9000,
        "Manju, tea stall": 0}
    assert book.total_due_paise == 70500
    assert all(not any(ch.isdigit() for ch in r.customer_label) for r in rows)  # never a phone number


async def test_demo_reset_past_orders_leave_this_weeks_reorder_alone(db, client, login):
    """p115: Sri Sai's two seeded orders are sent and in the past, so the Reorder screen still suggests this week's."""
    from app.db import sessionmaker
    from app.seed.load import load_demo
    from tests.conftest import DEMO_TODAY

    async with sessionmaker()() as s:
        await load_demo(s, DEMO_TODAY, with_books=True)
        await s.commit()
    h = await login(SHARMA_OWNER)
    sent = (await client.get(f"/v1/shops/{SHARMA}/reorder-suggestions?status=sent", headers=h)).json()["items"]
    assert len(sent) == 2 and all(o["for_on"] < DEMO_TODAY.isoformat() for o in sent)
    assert all(o["total_paise"] == sum(ln["amount_paise"] for ln in o["lines"]) > 0 for o in sent)
    new = await client.post(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=h)
    assert new.status_code == 201 and new.json()["status"] == "suggested"
