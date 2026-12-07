"""Privacy: a shop can never read another shop's sales or stock (ARCHITECTURE §8.1).

Signed in as Manjunatha Provisions (key bansal), every attempt to reach Sri Sai Super Mart (key sharma) must fail with 404 (not 403, so the
ids can't even be confirmed). Other roles get only what their row in §8.1 allows; response bodies are walked
for keys that role must never receive.
"""
import io
import uuid
from datetime import UTC, datetime

import pytest

from app.seed.load import sid
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL,
    BANSAL_OWNER,
    BANSAL_SALE,
    CAFE_HELPER,
    DHILLON,
    DRIVER,
    GOYAL,
    NAYAK,
    ROUTE_ID,
    SHARMA,
    SHARMA_LOT,
    SHARMA_OWNER,
    SHARMA_SALE,
)

pytestmark = pytest.mark.db


def keys(obj) -> set[str]:
    """Every key anywhere in a JSON body."""
    if isinstance(obj, dict):
        return set(obj) | set().union(*(keys(v) for v in obj.values()))
    if isinstance(obj, list):
        return set().union(*(keys(v) for v in obj)) if obj else set()
    return set()


def values(obj) -> set[str]:
    if isinstance(obj, dict):
        return set().union(*(values(v) for v in obj.values())) if obj else set()
    if isinstance(obj, list):
        return set().union(*(values(v) for v in obj)) if obj else set()
    return {str(obj)}


async def test_bansal_cannot_reach_sharma(seeded, client, login):
    h = await login(BANSAL_OWNER)
    attempts = [
        ("GET", f"/v1/sales?shop_id={SHARMA}", None),
        ("GET", f"/v1/sales/{SHARMA_SALE}", None),
        ("GET", f"/v1/shops/{SHARMA}", None),
        ("GET", f"/v1/shops/{SHARMA}/lots", None),
        ("GET", f"/v1/shops/{SHARMA}/consents", None),
        ("GET", f"/v1/shops/{SHARMA}/consent-status", None),
        ("GET", f"/v1/shops/{SHARMA}/stock-counts", None),
        ("POST", f"/v1/shops/{SHARMA}/consents", {"kind": "microphone", "text_version": "mic-v1", "locale": "hi"}),
        ("POST", "/v1/stock-counts", {"lot_id": str(SHARMA_LOT), "counted_qty": 0,
                                      "observed_at": datetime.now(UTC).isoformat()}),
        ("POST", f"/v1/consents/{sid('consent', 'sharma:microphone')}/revoke", None),
        ("GET", f"/v1/routes/{ROUTE_ID}", None),
    ]
    for method, url, body in attempts:
        r = await client.request(method, url, headers=h, json=body)
        assert r.status_code == 404, (method, url, r.status_code, r.text)
        assert str(SHARMA_LOT) not in r.text and "Sri Sai" not in r.text
    r = await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=h,
                          files={"file": ("s.csv", io.BytesIO(b"item_id,batch_code,expiry_on,mfg_on,qty\n"))})
    assert r.status_code == 404


async def test_bansal_lists_only_its_own(seeded, client, login):
    h = await login(BANSAL_OWNER)
    shops = (await client.get("/v1/shops", headers=h)).json()
    assert [s["id"] for s in shops] == [str(BANSAL)]
    page = (await client.get(f"/v1/sales?shop_id={BANSAL}&limit=200", headers=h)).json()
    assert page["items"] and {s["shop_id"] for s in page["items"]} == {str(BANSAL)}
    me = (await client.get("/v1/me", headers=h)).json()
    assert [s["id"] for s in me["shops"]] == [str(BANSAL)] and me["routes"] == []
    lots = (await client.get(f"/v1/shops/{BANSAL}/lots", headers=h)).json()
    assert {lt["shop_id"] for lt in lots} == {str(BANSAL)}


async def test_paging_tricks_stay_inside_the_shop(seeded, client, login):
    h = await login(BANSAL_OWNER)
    # A cursor from Sharma's sales, or a guessed one, can't pull Sharma's rows into Bansal's list.
    for cursor in (str(SHARMA_SALE), "ffffffff-ffff-7fff-bfff-ffffffffffff", str(uuid.uuid4())):
        r = await client.get(f"/v1/sales?shop_id={BANSAL}&cursor={cursor}&limit=200", headers=h)
        assert r.status_code == 422 and r.json()["code"] == "cursor_invalid"  # same answer for all three
    assert (await client.get(f"/v1/sales?shop_id={BANSAL}&cursor=nope", headers=h)).status_code == 422
    # Walking every page returns only Bansal's bills.
    seen, cursor = [], None
    while True:
        url = f"/v1/sales?shop_id={BANSAL}&limit=3" + (f"&cursor={cursor}" if cursor else "")
        page = (await client.get(url, headers=h)).json()
        seen += page["items"]
        cursor = page["next_cursor"]
        if not cursor:
            break
    assert seen and {s["shop_id"] for s in seen} == {str(BANSAL)}
    assert len({s["id"] for s in seen}) == len(seen)


async def test_guessed_ids_are_404(seeded, client, login):
    h = await login(BANSAL_OWNER)
    for url in (f"/v1/sales/{uuid.uuid4()}", f"/v1/shops/{uuid.uuid4()}/lots", f"/v1/routes/{uuid.uuid4()}"):
        assert (await client.get(url, headers=h)).status_code == 404


async def test_distributor_never_sees_bill_lines(seeded, client, login):
    for phone in (ADMIN, ACCOUNTANT):
        h = await login(phone)
        assert (await client.get(f"/v1/sales?shop_id={SHARMA}", headers=h)).status_code == 404
        assert (await client.get(f"/v1/sales/{SHARMA_SALE}", headers=h)).status_code == 404
        assert (await client.get(f"/v1/sales/{BANSAL_SALE}", headers=h)).status_code == 404


async def test_admin_sees_consent_status_only(seeded, client, login):
    h = await login(ADMIN)
    assert (await client.get(f"/v1/shops/{SHARMA}/consents", headers=h)).status_code == 403
    status = (await client.get(f"/v1/shops/{SHARMA}/consent-status", headers=h)).json()
    assert {s["kind"] for s in status} == {"microphone", "notification_access", "data_use"}
    assert keys(status) == {"kind", "live", "since"}
    acc = await login(ACCOUNTANT)
    assert (await client.get(f"/v1/shops/{SHARMA}/consent-status", headers=acc)).status_code == 403


async def test_driver_gets_no_prices_no_sales_no_stock(seeded, client, login):
    h = await login(DRIVER)
    me = (await client.get("/v1/me", headers=h)).json()
    assert [r["id"] for r in me["routes"]] == [str(ROUTE_ID)] and me["shops"] == []
    route = (await client.get(f"/v1/routes/{ROUTE_ID}", headers=h)).json()
    assert not {k for k in keys(route) if "paise" in k}
    for url in ("/v1/catalogue", "/v1/shops", "/v1/batches", "/v1/catalogue/items"):
        assert (await client.get(url, headers=h)).status_code == 403, url
    assert (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).status_code == 403
    assert (await client.get(f"/v1/sales?shop_id={SHARMA}", headers=h)).status_code == 404
    assert (await client.get(f"/v1/sales/{SHARMA_SALE}", headers=h)).status_code == 404


async def test_cafe_helper_sees_only_assigned_shops_and_no_bills(seeded, client, login):
    h = await login(CAFE_HELPER)
    shops = (await client.get("/v1/shops", headers=h)).json()
    assert {s["id"] for s in shops} == {str(DHILLON), str(GOYAL), str(NAYAK)}
    assert (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).status_code == 404
    assert (await client.get(f"/v1/shops/{DHILLON}/lots", headers=h)).status_code == 200
    # Assigned, but bills are not part of a café helper's job.
    assert (await client.get(f"/v1/sales?shop_id={DHILLON}", headers=h)).status_code == 404
    # Only the consents this helper witnessed.
    consents = (await client.get(f"/v1/shops/{DHILLON}/consents", headers=h)).json()
    assert consents and all(c["assisted_by_user_id"] for c in consents)


async def test_shop_view_of_catalogue_has_no_distributor_cost(seeded, client, login):
    h = await login(SHARMA_OWNER)
    items = (await client.get("/v1/catalogue", headers=h)).json()
    assert items and "unit_cost_paise" not in keys(items)
    assert (await client.get("/v1/catalogue/items", headers=h)).status_code == 403


async def test_no_other_shop_data_in_any_shop_response(seeded, client, login):
    """Walk every GET a shop owner can make; none may mention another shop's id."""
    h = await login(BANSAL_OWNER)
    others = {str(SHARMA), str(DHILLON), str(GOYAL), str(SHARMA_LOT), str(SHARMA_SALE)}
    for url in ("/v1/me", "/v1/shops", f"/v1/shops/{BANSAL}", f"/v1/shops/{BANSAL}/lots",
                f"/v1/shops/{BANSAL}/consents", f"/v1/shops/{BANSAL}/consent-status",
                f"/v1/shops/{BANSAL}/stock-counts", f"/v1/sales?shop_id={BANSAL}&limit=200", "/v1/catalogue"):
        r = await client.get(url, headers=h)
        assert r.status_code == 200, url
        assert not (values(r.json()) & others), url
