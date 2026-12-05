"""Tenancy: two distributors with the same item slugs and route names never see each other.

The second distributor (Mysuru) is built through the API by its own admin, so every write path is used.
"""
import io
import uuid
from datetime import UTC, datetime

import pytest
from sqlmodel import select

from app.models.tables import AppUser, CatalogueItem, Distributor, Lot, Route, Shop
from app.seed.load import ROUTE_NAME
from tests.demo_ids import ADMIN, BANSAL_OWNER, DISTRIBUTOR_ID, ROUTE_ID, SHARMA, SHARMA_LOT, SHARMA_SALE

pytestmark = pytest.mark.db

OTHER_ADMIN = "+919111100001"
OTHER_OWNER = "+919111100002"


@pytest.fixture
async def other(seeded, client, login):
    """A second tenant: Mysuru distributor, a route with the demo route's exact name, item `surf_20`, one shop."""
    from app.db import sessionmaker

    d = uuid.uuid4()
    async with sessionmaker()() as s:
        s.add(Distributor(id=d, name="Chamundi Traders", city="Mysuru"))
        await s.flush()
        s.add(AppUser(distributor_id=d, phone=OTHER_ADMIN, name="Other admin", role="distributor_admin"))
        s.add(Route(id=(r := uuid.uuid4()), distributor_id=d, name=ROUTE_NAME, depot_lat=12.31, depot_lng=76.65))
        await s.commit()
    h = await login(OTHER_ADMIN)
    shop = (await client.post("/v1/shops", headers=h, json={
        "route_id": str(r), "name": "Siddappa Stores", "shop_type": "kirana", "address": "Devaraja Market, Mysuru",
        "lat": 12.31, "lng": 76.65, "weekly_budget_paise": 500000})).json()
    owner = (await client.post("/v1/users", headers=h, json={
        "phone": OTHER_OWNER, "name": "Siddappa", "role": "shop_owner", "shop_ids": [shop["id"]]})).json()
    item = await client.post("/v1/catalogue/items", headers=h, json={
        "id": "surf_20", "name": "Surf Excel", "pack": "₹20 pack", "category": "home care", "mrp_paise": 2000,
        "unit_cost_paise": 1700, "shelf_life_days": 540, "local_names": {"hi": ["सर्फ़"]}})
    assert item.status_code == 201, item.text
    csv = b"item_id,batch_code,expiry_on,mfg_on,qty\nsurf_20,S0902,2027-06-01,,5\n"
    imp = await client.post(f"/v1/shops/{shop['id']}/imports/tally", headers=h, files={"file": ("t.csv", io.BytesIO(csv))})
    assert imp.status_code == 201, imp.text
    lots = (await client.get(f"/v1/shops/{shop['id']}/lots", headers=h)).json()
    return {"id": d, "route": r, "shop": uuid.UUID(shop["id"]), "owner": uuid.UUID(owner["id"]), "h": h,
            "lot": uuid.UUID(lots[0]["id"]), "batch": uuid.UUID(lots[0]["batch_id"])}


async def test_lists_never_cross_tenants(other, client, login):
    ours = await login(ADMIN)
    theirs = other["h"]
    for url in ("/v1/routes", "/v1/shops", "/v1/users", "/v1/batches", "/v1/catalogue", "/v1/catalogue/items"):
        a, b = (await client.get(url, headers=ours)).json(), (await client.get(url, headers=theirs)).json()
        ids_a = {x["id"] for x in a} if url != "/v1/catalogue" else set()
        ids_b = {x["id"] for x in b} if url != "/v1/catalogue" else set()
        assert not (ids_a & ids_b - {"surf_20"}), url
    their_items = (await client.get("/v1/catalogue", headers=theirs)).json()
    assert [i["id"] for i in their_items] == ["surf_20"]
    assert (await client.get("/v1/distributor", headers=theirs)).json()["synthetic"] is False


async def test_other_tenant_ids_are_404_both_ways(other, client, login):
    ours = await login(ADMIN)
    theirs = other["h"]
    for url in (f"/v1/shops/{other['shop']}", f"/v1/shops/{other['shop']}/lots", f"/v1/routes/{other['route']}",
                f"/v1/shops/{other['shop']}/consent-status", f"/v1/shops/{other['shop']}/stock-counts"):
        assert (await client.get(url, headers=ours)).status_code == 404, url
    for url in (f"/v1/shops/{SHARMA}", f"/v1/shops/{SHARMA}/lots", f"/v1/routes/{ROUTE_ID}",
                f"/v1/sales/{SHARMA_SALE}", f"/v1/shops/{SHARMA}/consent-status"):
        assert (await client.get(url, headers=theirs)).status_code == 404, url
    patches = [(f"/v1/shops/{SHARMA}", {"name": "Taken"}), (f"/v1/users/{other['owner']}", {"name": "x"})]
    assert (await client.patch(patches[0][0], headers=theirs, json=patches[0][1])).status_code == 404
    assert (await client.patch(patches[1][0], headers=ours, json=patches[1][1])).status_code == 404
    # Assigning another tenant's shop or route to a user is refused.
    r = await client.post("/v1/users", headers=ours, json={"phone": "+919222200001", "name": "X", "role": "shop_owner",
                                                           "shop_ids": [str(other["shop"])]})
    assert r.status_code == 404
    r = await client.post("/v1/shops", headers=ours, json={"route_id": str(other["route"]), "name": "Nope",
                                                           "shop_type": "kirana", "address": "Somewhere", "lat": 30, "lng": 76})
    assert r.status_code == 404
    # Writes against the other tenant's lot or shop.
    r = await client.post("/v1/stock-counts", headers=theirs, json={
        "lot_id": str(SHARMA_LOT), "counted_qty": 0, "observed_at": datetime.now(UTC).isoformat()})
    assert r.status_code == 404
    r = await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=theirs,
                          files={"file": ("t.csv", io.BytesIO(b"item_id,batch_code,expiry_on,mfg_on,qty\n"))})
    assert r.status_code == 404


async def test_same_slug_is_two_items(other):
    from app.db import sessionmaker

    async with sessionmaker()() as s:
        rows = (await s.exec(select(CatalogueItem).where(CatalogueItem.id == "surf_20"))).all()
    assert {r.distributor_id for r in rows} == {DISTRIBUTOR_ID, other["id"]}


async def test_tenant_guard_filters_an_unfiltered_query(other):
    """Even a query that forgets `distributor_id` returns only the bound tenant's rows."""
    from app.db import bind_tenant, sessionmaker

    async with sessionmaker()() as s:
        bind_tenant(s, other["id"])
        assert {sh.id for sh in (await s.exec(select(Shop))).all()} == {other["shop"]}
        assert {lt.id for lt in (await s.exec(select(Lot))).all()} == {other["lot"]}
        assert [d.id for d in (await s.exec(select(Distributor))).all()] == [other["id"]]
        assert await s.get(Shop, SHARMA) is None
        joined = (await s.exec(select(Lot, Shop).join(Shop, Shop.id == Lot.shop_id))).all()
        assert {lt.id for lt, _ in joined} == {other["lot"]}
    async with sessionmaker()() as s:  # unbound sessions (login, seed, migrations) see everything
        assert len((await s.exec(select(Distributor))).all()) == 2


async def test_owner_of_other_tenant_cannot_sign_into_ours(other, client, login):
    h = await login(OTHER_OWNER)
    me = (await client.get("/v1/me", headers=h)).json()
    assert me["distributor"]["id"] == str(other["id"]) and [s["id"] for s in me["shops"]] == [str(other["shop"])]
    assert (await client.get(f"/v1/sales?shop_id={SHARMA}", headers=h)).status_code == 404
    ours = await login(BANSAL_OWNER)
    assert (await client.get(f"/v1/sales?shop_id={other['shop']}", headers=ours)).status_code == 404
