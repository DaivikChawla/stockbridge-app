"""One test per endpoint (happy path plus a validation or permission error), and the write-path behaviour:
import all-or-nothing, idempotent retries, stock counts applied or flagged, outbox events, demo reset."""
import io
import uuid
from datetime import UTC, datetime, timedelta

import pytest
from sqlmodel import select

from app.models.tables import AuditEvent, Event, Lot
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL,
    BANSAL_OWNER,
    CAFE_HELPER,
    DHILLON,
    DHILLON_OWNER,
    DRIVER,
    ROUTE_ID,
    SHARMA,
    SHARMA_LOT,
    SHARMA_OWNER,
    SHARMA_SALE,
)

pytestmark = pytest.mark.db
CSV_HEAD = b"item_id,batch_code,expiry_on,mfg_on,qty\n"


async def _session():
    from app.db import sessionmaker
    return sessionmaker()()


async def events() -> list[Event]:
    async with await _session() as s:
        return list((await s.exec(select(Event).order_by(Event.seq))).all())


# ---------------------------------------------------------------- health, me, distributor, routes


async def test_health(seeded, client):
    r = await client.get("/v1/healthz")
    assert r.status_code == 200 and r.json() == {"status": "ok", "database": True, "schema_current": None}


async def test_ready_is_503_without_the_database(seeded, client):
    from app.db import get_session
    from app.main import app

    assert (await client.get("/v1/readyz")).json() == {"status": "ok", "database": True, "schema_current": True}

    class Down:
        async def exec(self, *_a, **_k):
            raise OSError("database unreachable")

    async def down():
        yield Down()

    app.dependency_overrides[get_session] = down
    try:
        r = await client.get("/v1/readyz")
        assert r.status_code == 503 and r.json() == {"status": "unavailable", "database": False,
                                                     "schema_current": None}
        assert (await client.get("/v1/healthz")).status_code == 200  # liveness stays up
    finally:
        app.dependency_overrides.pop(get_session, None)


async def test_ready_is_503_when_migrations_are_behind(seeded, client, monkeypatch):
    from app.api import demo

    monkeypatch.setattr(demo, "alembic_head", lambda: "9999")
    r = await client.get("/v1/readyz")
    assert r.status_code == 503 and r.json() == {"status": "unavailable", "database": True, "schema_current": False}


async def test_me_for_each_role(seeded, client, login):
    for phone, role in ((ADMIN, "distributor_admin"), (ACCOUNTANT, "accountant"), (DRIVER, "delivery_partner"),
                        (CAFE_HELPER, "helper"), (SHARMA_OWNER, "shop_owner")):
        me = (await client.get("/v1/me", headers=await login(phone))).json()
        assert me["user"]["role"] == role and me["distributor"]["synthetic"] is True
    admin_me = (await client.get("/v1/me", headers=await login(ADMIN))).json()
    assert len(admin_me["shops"]) == 11 and len(admin_me["routes"]) == 1


async def test_distributor_read_and_policy(seeded, client, login):
    h = await login(ADMIN)
    d = (await client.get("/v1/distributor", headers=h)).json()
    assert d["policy"]["rate_window_days"] == 28 and d["synthetic"] is True
    r = await client.patch("/v1/distributor", headers=h, json={"policy": {**d["policy"], "min_sell_days": 10}})
    assert r.status_code == 200 and r.json()["policy"]["min_sell_days"] == 10
    r = await client.patch("/v1/distributor", headers=h, json={"policy": {**d["policy"], "surprise": 1}})
    assert r.status_code == 422
    assert (await client.patch("/v1/distributor", headers=await login(ACCOUNTANT), json={"policy": d["policy"]})
            ).status_code == 403
    assert (await client.get("/v1/distributor", headers=await login(SHARMA_OWNER))).status_code == 403


async def test_routes(seeded, client, login):
    h = await login(ADMIN)
    routes = (await client.get("/v1/routes", headers=h)).json()
    assert [r["name"] for r in routes] == ["Route 4, Jayanagar to JP Nagar"] and routes[0]["visit_days"] == [2, 4]
    assert (await client.get(f"/v1/routes/{ROUTE_ID}", headers=h)).json()["twin_today"] == "2026-12-12"
    assert (await client.get("/v1/routes", headers=await login(SHARMA_OWNER))).status_code == 403
    assert (await client.get(f"/v1/routes/{ROUTE_ID}", headers=await login(DRIVER))).status_code == 200
    assert (await client.get("/v1/routes/not-a-uuid", headers=h)).status_code == 422


# ---------------------------------------------------------------- shops and users


async def test_shops_crud(seeded, client, login):
    h = await login(ADMIN)
    shops = (await client.get(f"/v1/shops?route_id={ROUTE_ID}", headers=h)).json()
    assert len(shops) == 11
    bansal = next(s for s in shops if s["id"] == str(BANSAL))
    assert bansal["budget_left_paise"] == 800000 - 624000
    r = await client.post("/v1/shops", headers=h, json={
        "route_id": str(ROUTE_ID), "name": "Bedi Provision Store", "shop_type": "provision store",
        "address": "Jayanagar 9th Block, Bengaluru", "lat": 12.921, "lng": 77.594, "weekly_budget_paise": 400000})
    assert r.status_code == 201
    new = r.json()
    r = await client.patch(f"/v1/shops/{new['id']}", headers=h, json={"weekly_budget_paise": 450000})
    assert r.status_code == 200 and r.json()["weekly_budget_paise"] == 450000
    assert (await client.patch(f"/v1/shops/{new['id']}", headers=h, json={"lat": 120})).status_code == 422
    assert (await client.patch(f"/v1/shops/{new['id']}", headers=h, json={"name": None})).status_code == 422
    assert (await client.get(f"/v1/shops/{SHARMA}", headers=await login(SHARMA_OWNER))).status_code == 200
    owner = await login(SHARMA_OWNER)
    assert (await client.patch(f"/v1/shops/{SHARMA}", headers=owner, json={"name": "Mine"})).status_code == 403
    assert (await client.post("/v1/shops", headers=owner, json={
        "route_id": str(ROUTE_ID), "name": "X Store", "shop_type": "kirana", "address": "Somewhere", "lat": 30,
        "lng": 76})).status_code == 403


async def test_users_crud(seeded, client, login):
    h = await login(ADMIN)
    users = (await client.get("/v1/users", headers=h)).json()
    assert len(users) == 15
    r = await client.post("/v1/users", headers=h, json={"phone": "+919000000201", "name": "Counter helper",
                                                        "role": "helper", "locale": "hi", "shop_ids": [str(SHARMA)]})
    assert r.status_code == 201 and r.json()["shop_ids"] == [str(SHARMA)]
    uid = r.json()["id"]
    assert (await client.patch(f"/v1/users/{uid}", headers=h, json={"locale": "pa"})).status_code == 422
    dup = await client.post("/v1/users", headers=h, json={"phone": "+919000000201", "name": "Again", "role": "helper"})
    assert dup.status_code == 409 and dup.json()["code"] == "phone_taken"
    bad = await client.post("/v1/users", headers=h, json={"phone": "+919000000202", "name": "D",
                                                          "role": "delivery_partner", "shop_ids": [str(SHARMA)]})
    assert bad.status_code == 422 and bad.json()["code"] == "scope_invalid"
    r = await client.patch(f"/v1/users/{uid}", headers=h, json={"shop_ids": [str(SHARMA), str(BANSAL)]})
    assert sorted(r.json()["shop_ids"]) == sorted([str(SHARMA), str(BANSAL)])
    me = next(u for u in users if u["phone"] == ADMIN)
    assert (await client.patch(f"/v1/users/{me['id']}", headers=h, json={"disabled": True})).status_code == 422
    assert (await client.patch(f"/v1/users/{uuid.uuid4()}", headers=h, json={"name": "x"})).status_code == 404
    assert (await client.get("/v1/users", headers=await login(ACCOUNTANT))).status_code == 403
    # A counter helper (not a café helper) reads the shop's bills.
    helper = await login("+919000000201")
    assert (await client.get(f"/v1/sales/{SHARMA_SALE}", headers=helper)).status_code == 200


# ---------------------------------------------------------------- catalogue and batches


async def test_catalogue(seeded, client, login):
    owner = await login(SHARMA_OWNER)
    items = (await client.get("/v1/catalogue", headers=owner)).json()
    assert len(items) == 31  # p70: 18 fixed items + 13 checked real-MRP items
    ids = {i["id"] for i in items}
    assert "amul_butter_100" in ids and "kitkat_10" not in ids  # p70: checked items live, the rest archived
    surf = next(i for i in items if i["id"] == "surf_20")
    assert surf["mrp_paise"] == 2000 and "surf bada" in surf["aliases"] and surf["local_names"]["hi"] and "pa" not in surf["local_names"]
    h = await login(ADMIN)
    costs = (await client.get("/v1/catalogue/items", headers=h)).json()
    assert next(i for i in costs if i["id"] == "surf_20")["unit_cost_paise"] == 1700
    assert not next(i for i in costs if i["id"] == "kitkat_10")["active"]
    new = {"id": "sunfeast_yippee_15", "name": "Sunfeast YiPPee!", "pack": "70 g", "category": "noodles",
           "mrp_paise": 1500, "unit_cost_paise": 1250, "shelf_life_days": 270, "aliases": ["yippee"],
           "local_names": {"hi": ["यिप्पी"]}}
    assert (await client.post("/v1/catalogue/items", headers=h, json=new)).status_code == 201
    assert (await client.post("/v1/catalogue/items", headers=h, json=new)).status_code == 409
    assert (await client.post("/v1/catalogue/items", headers=h, json={**new, "id": "Bad Id"})).status_code == 422
    assert (await client.post("/v1/catalogue/items", headers=h, json={**new, "id": "zz_1", "local_names": {"fr": ["x"]}})
            ).status_code == 422
    r = await client.patch("/v1/catalogue/items/sunfeast_yippee_15", headers=h, json={"active": False})
    assert r.status_code == 200 and r.json()["active"] is False
    assert len((await client.get("/v1/catalogue", headers=owner)).json()) == 31
    assert (await client.patch("/v1/catalogue/items/nope", headers=h, json={"active": False})).status_code == 404
    assert (await client.post("/v1/catalogue/items", headers=owner, json=new)).status_code == 403


async def test_batches(seeded, client, login):
    h = await login(ADMIN)
    assert len((await client.get("/v1/batches", headers=h)).json()) == 43  # 24, plus 19 at Sri Sai (p86)
    assert len((await client.get("/v1/batches?item_id=horlicks_500", headers=h)).json()) == 2
    body = {"item_id": "horlicks_500", "batch_code": "B2401", "expiry_on": "2027-11-30", "mfg_on": "2026-11-30"}
    assert (await client.post("/v1/batches", headers=h, json=body)).status_code == 201
    assert (await client.post("/v1/batches", headers=h, json=body)).status_code == 409
    assert (await client.post("/v1/batches", headers=h, json={**body, "batch_code": "B2", "mfg_on": "2028-01-01"})
            ).status_code == 422
    assert (await client.post("/v1/batches", headers=h, json={**body, "item_id": "ghost_1"})).status_code == 404
    acc = await login(ACCOUNTANT)
    assert (await client.get("/v1/batches", headers=acc)).status_code == 200
    assert (await client.post("/v1/batches", headers=acc, json={**body, "batch_code": "B3"})).status_code == 403


# ---------------------------------------------------------------- lots and sales


async def test_lots(seeded, client, login):
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=await login(SHARMA_OWNER))).json()
    horlicks = next(lt for lt in lots if lt["id"] == str(SHARMA_LOT))
    assert horlicks["days_to_expiry"] == 41 and horlicks["qty"] == 9 and horlicks["batch_code"] == "B2307"
    bread = next(lt for lt in lots if lt["item_id"] == "bread_400")
    assert bread["days_to_expiry"] == 2
    assert lots == sorted(lots, key=lambda lt: (lt["expiry_on"], lt["item_id"]))
    assert (await client.get(f"/v1/shops/{SHARMA}/lots", headers=await login(ACCOUNTANT))).status_code == 200


async def test_sales_read(seeded, client, login):
    h = await login(SHARMA_OWNER)
    page = (await client.get(f"/v1/sales?shop_id={SHARMA}&limit=5", headers=h)).json()
    assert len(page["items"]) == 5 and page["next_cursor"]
    sale = page["items"][0]
    assert sale["payment_source"] == "simulated_upi" and sale["lines"]
    assert sum(ln["qty"] * ln["unit_price_paise"] for ln in sale["lines"]) == sale["total_paise"]
    one = (await client.get(f"/v1/sales/{sale['id']}", headers=h)).json()
    assert one == sale
    assert (await client.get("/v1/sales", headers=h)).status_code == 422  # shop_id is required
    assert (await client.get(f"/v1/sales?shop_id={SHARMA}&limit=500", headers=h)).status_code == 422


# ---------------------------------------------------------------- consents


async def test_consent_grant_and_revoke(seeded, client, login):
    h = await login(SHARMA_OWNER)
    live = [c for c in (await client.get(f"/v1/shops/{SHARMA}/consents", headers=h)).json() if c["live"]]
    mic = next(c for c in live if c["kind"] == "microphone")
    r = await client.post(f"/v1/consents/{mic['id']}/revoke", headers=h)
    assert r.status_code == 200 and r.json()["revoked_at"] and r.json()["live"] is False
    again = await client.post(f"/v1/consents/{mic['id']}/revoke", headers=h)
    assert again.json()["revoked_at"] == r.json()["revoked_at"]
    g = await client.post(f"/v1/shops/{SHARMA}/consents", headers=h,
                          json={"kind": "microphone", "text_version": "mic-v2", "locale": "hi"})
    assert g.status_code == 201 and g.json()["live"] and g.json()["id"] != mic["id"]
    assert datetime.fromisoformat(g.json()["granted_at"]) >= datetime.fromisoformat(r.json()["revoked_at"])
    dup = await client.post(f"/v1/shops/{SHARMA}/consents", headers=h,
                            json={"kind": "microphone", "text_version": "mic-v2", "locale": "hi"})
    assert dup.status_code == 200 and dup.json()["id"] == g.json()["id"]
    hist = (await client.get(f"/v1/shops/{SHARMA}/consents", headers=h)).json()
    assert len([c for c in hist if c["kind"] == "microphone"]) == 2
    status = {s["kind"]: s for s in (await client.get(f"/v1/shops/{SHARMA}/consent-status", headers=h)).json()}
    assert status["microphone"]["live"] is True
    bad = await client.post(f"/v1/shops/{SHARMA}/consents", headers=h,
                            json={"kind": "camera", "text_version": "cam-v1", "locale": "hi"})
    assert bad.status_code == 422
    async with await _session() as s:
        acts = [a.action for a in (await s.exec(select(AuditEvent).order_by(AuditEvent.at))).all()]
    assert acts == ["consent.revoked", "consent.granted"]


async def test_helper_records_consent_for_the_owner(seeded, client, login):
    h = await login(CAFE_HELPER)
    dhillon = await login(DHILLON_OWNER)
    status = (await client.get(f"/v1/shops/{DHILLON}/consent-status", headers=dhillon)).json()
    assert {s["kind"]: s["live"] for s in status}["microphone"] is False
    r = await client.post(f"/v1/shops/{DHILLON}/consents", headers=h,
                          json={"kind": "microphone", "text_version": "mic-v1", "locale": "hi"})
    assert r.status_code == 201
    me = (await client.get("/v1/me", headers=h)).json()["user"]["id"]
    owner = (await client.get("/v1/me", headers=dhillon)).json()["user"]["id"]
    assert r.json()["assisted_by_user_id"] == me and r.json()["user_id"] == owner
    # Only the owner withdraws consent.
    assert (await client.post(f"/v1/consents/{r.json()['id']}/revoke", headers=h)).status_code == 403
    assert (await client.post(f"/v1/consents/{r.json()['id']}/revoke", headers=dhillon)).status_code == 200


# ---------------------------------------------------------------- stock counts


def _now(**delta) -> str:
    return (datetime.now(UTC) + timedelta(**delta)).isoformat()


async def test_stock_count_applies_and_emits_an_event(seeded, client, login):
    h = await login(SHARMA_OWNER)
    before = await events()
    r = await client.post("/v1/stock-counts", headers=h, json={"lot_id": str(SHARMA_LOT), "counted_qty": 7,
                                                               "observed_at": _now()})
    assert r.status_code == 201 and r.json()["status"] == "applied" and r.json()["system_qty"] == 9
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).json()
    assert next(lt for lt in lots if lt["id"] == str(SHARMA_LOT))["qty"] == 7
    evs = await events()
    assert len(evs) == len(before) + 1 and evs[-1].type == "stock.changed"
    assert evs[-1].audiences == [f"route:{ROUTE_ID}", f"shop:{SHARMA}"]
    page = (await client.get(f"/v1/shops/{SHARMA}/stock-counts", headers=h)).json()
    assert [c["id"] for c in page["items"]] == [r.json()["id"]]
    assert (await client.get(f"/v1/shops/{SHARMA}/stock-counts", headers=await login(ADMIN))).status_code == 200


async def test_stale_stock_count_is_flagged_not_applied(seeded, client, login):
    h = await login(SHARMA_OWNER)
    # Seeded stock changed when the seed ran; a count observed two days ago is older than that.
    r = await client.post("/v1/stock-counts", headers=h, json={"lot_id": str(SHARMA_LOT), "counted_qty": 3,
                                                               "observed_at": _now(days=-2)})
    assert r.status_code == 201 and r.json()["status"] == "flagged"
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).json()
    assert next(lt for lt in lots if lt["id"] == str(SHARMA_LOT))["qty"] == 9


async def test_count_below_reserved_is_flagged(seeded, client, login):
    async with await _session() as s:
        lot = await s.get(Lot, SHARMA_LOT)
        lot.reserved_qty = 5
        await s.commit()
    h = await login(SHARMA_OWNER)
    r = await client.post("/v1/stock-counts", headers=h, json={"lot_id": str(SHARMA_LOT), "counted_qty": 2,
                                                               "observed_at": _now()})
    assert r.json()["status"] == "flagged"


async def test_stock_count_permissions_and_validation(seeded, client, login):
    body = {"lot_id": str(SHARMA_LOT), "counted_qty": 1, "observed_at": _now()}
    assert (await client.post("/v1/stock-counts", headers=await login(ADMIN), json=body)).status_code == 403
    assert (await client.post("/v1/stock-counts", headers=await login(DRIVER), json=body)).status_code == 403
    h = await login(SHARMA_OWNER)
    assert (await client.post("/v1/stock-counts", headers=h, json={**body, "counted_qty": -1})).status_code == 422
    assert (await client.post("/v1/stock-counts", headers=h, json={**body, "lot_id": str(uuid.uuid4())})
            ).status_code == 404


async def test_idempotent_retry_returns_the_stored_response(seeded, client, login):
    h = {**await login(SHARMA_OWNER), "Idempotency-Key": str(uuid.uuid4())}
    body = {"lot_id": str(SHARMA_LOT), "counted_qty": 8, "observed_at": _now()}
    first = await client.post("/v1/stock-counts", headers=h, json=body)
    second = await client.post("/v1/stock-counts", headers=h, json=body)
    assert first.status_code == second.status_code == 201
    assert first.json() == second.json() and second.headers.get("idempotent-replayed") == "true"
    page = (await client.get(f"/v1/shops/{SHARMA}/stock-counts", headers=h)).json()
    assert len(page["items"]) == 1
    other = await client.post("/v1/stock-counts", headers=h, json={**body, "counted_qty": 6})
    assert other.status_code == 422 and other.json()["code"] == "idempotency_mismatch"


# ---------------------------------------------------------------- simulated import


async def test_import_creates_and_tops_up(seeded, client, login):
    h = await login(ADMIN)
    csv = CSV_HEAD + b"horlicks_500,B2307,2027-01-22,,3\nkissan_jam_200,KJ1201,2027-05-01,2026-11-01,6\n"
    # Batch B2307 is seeded with expiry today + 41 = 2027-01-22: re-importing it tops up Sharma's lot.
    r = await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=h, files={"file": ("s.csv", io.BytesIO(csv))})
    assert r.status_code == 201, r.text
    body = r.json()
    assert body["simulated"] is True and body["label"] == "Simulated import"
    assert (body["batches_created"], body["batches_reused"], body["lots_created"], body["lots_topped_up"]) == (1, 1, 1, 1)
    # Keyed by batch too: Sri Sai already holds a jar batch from the seed (p86), the import adds a second.
    lots = {(lt["item_id"], lt["batch_code"]): lt for lt in (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).json()}
    assert lots[("horlicks_500", "B2307")]["qty"] == 12 and lots[("kissan_jam_200", "KJ1201")]["qty"] == 6
    assert lots[("kissan_jam_200", "KJ1201")]["source"] == "opening"
    assert (await events())[-1].payload["reason"] == "simulated_import"


async def test_import_is_all_or_nothing(seeded, client, login):
    h = await login(ADMIN)
    csv = CSV_HEAD + (b"kissan_jam_200,KJ1,2027-05-01,,6\n"        # fine
                      b"ghost_item,G1,2027-05-01,,1\n"            # not in the catalogue
                      b"horlicks_500,B2307,2027-03-01,,1\n"       # known batch, other expiry
                      b"maggi_14,M1,01/05/2027,,1\n"              # bad date
                      b"maggi_14,M2,2027-05-01,,0\n")             # bad qty
    r = await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=h, files={"file": ("s.csv", io.BytesIO(csv))})
    assert r.status_code == 422 and r.json()["code"] == "import_invalid"
    assert [(e["row"], e["field"]) for e in r.json()["errors"]] == [
        (2, "item_id"), (3, "expiry_on"), (4, "expiry_on"), (5, "qty")]
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=h)).json()
    assert ("kissan_jam_200", "KJ1") not in {(lt["item_id"], lt["batch_code"]) for lt in lots}
    for bad in (b"wrong,header\n", b"", b"\xff\xfe"):
        r = await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=h, files={"file": ("s.csv", io.BytesIO(bad))})
        assert r.status_code == 422


async def test_import_roles(seeded, client, login):
    csv = CSV_HEAD + b"vim_bar_10,VB1,2028-01-01,,10\n"
    f = {"file": ("s.csv", io.BytesIO(csv))}
    assert (await client.post(f"/v1/shops/{DHILLON}/imports/tally", headers=await login(CAFE_HELPER), files=f)
            ).status_code == 201
    f = {"file": ("s.csv", io.BytesIO(csv))}
    assert (await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=await login(SHARMA_OWNER), files=f)
            ).status_code == 403
    f = {"file": ("s.csv", io.BytesIO(csv))}
    assert (await client.post(f"/v1/shops/{SHARMA}/imports/tally", headers=await login(ACCOUNTANT), files=f)
            ).status_code == 403


# ---------------------------------------------------------------- demo reset


async def test_demo_reset_restores_the_story(seeded, client, login):
    owner = await login(SHARMA_OWNER)
    await client.post("/v1/stock-counts", headers=owner, json={"lot_id": str(SHARMA_LOT), "counted_qty": 0,
                                                               "observed_at": _now()})
    h = await login(ADMIN)
    seq_before = (await events())[-1].seq
    r = await client.post("/v1/demo/reset?today=2026-12-27", headers=h)
    assert r.status_code == 200 and r.json()["simulated"] is True and r.json()["counts"]["shops"] == 11
    lots = (await client.get(f"/v1/shops/{SHARMA}/lots", headers=owner)).json()  # old token still works
    horlicks = next(lt for lt in lots if lt["id"] == str(SHARMA_LOT))
    assert horlicks["qty"] == 9 and horlicks["days_to_expiry"] == 41 and horlicks["expiry_on"] == "2027-02-06"
    evs = await events()
    assert [e.type for e in evs] == ["demo.reset"] and evs[0].seq > seq_before  # the cursor never goes back
    assert (await client.post("/v1/demo/reset", headers=owner)).status_code == 403


async def test_demo_reset_is_hidden_outside_demo_mode(seeded, client, login, monkeypatch):
    from app.config import get_settings

    h = await login(ADMIN)
    monkeypatch.setattr(get_settings(), "demo_mode", False)
    assert (await client.post("/v1/demo/reset", headers=h)).status_code == 404


async def test_problem_json_for_unknown_paths(seeded, client):
    r = await client.get("/v1/nope")
    assert r.status_code == 404 and r.headers["content-type"].startswith("application/problem+json")


async def test_concurrent_retries_run_the_change_once(seeded, client, login):
    """Two copies of the same outbox item racing: one runs, the other gets the stored response."""
    import asyncio

    h = {**await login(SHARMA_OWNER), "Idempotency-Key": str(uuid.uuid4())}
    body = {"lot_id": str(SHARMA_LOT), "counted_qty": 5, "observed_at": _now()}
    a, b = await asyncio.gather(client.post("/v1/stock-counts", headers=h, json=body),
                                client.post("/v1/stock-counts", headers=h, json=body))
    assert a.status_code == b.status_code == 201 and a.json() == b.json()
    page = (await client.get(f"/v1/shops/{SHARMA}/stock-counts", headers=h)).json()
    assert len(page["items"]) == 1


async def test_consent_changes_emit_events(seeded, client, login):
    h = await login(SHARMA_OWNER)
    live = [c for c in (await client.get(f"/v1/shops/{SHARMA}/consents", headers=h)).json() if c["live"]]
    data_use = next(c for c in live if c["kind"] == "data_use")
    await client.post(f"/v1/consents/{data_use['id']}/revoke", headers=h)
    ev = (await events())[-1]
    assert ev.type == "consent.changed" and ev.payload == {"shop_id": str(SHARMA), "kind": "data_use", "live": False}
    assert ev.audiences == [f"route:{ROUTE_ID}", f"shop:{SHARMA}"]
    await client.post(f"/v1/consents/{data_use['id']}/revoke", headers=h)  # no change, no event
    assert (await events())[-1].id == ev.id


async def test_sales_are_newest_first(seeded, client, login):
    h = await login(SHARMA_OWNER)
    seen, cursor = [], None
    while True:
        page = (await client.get(f"/v1/sales?shop_id={SHARMA}&limit=7" + (f"&cursor={cursor}" if cursor else ""),
                                 headers=h)).json()
        seen += page["items"]
        if not (cursor := page["next_cursor"]):
            break
    times = [s["client_created_at"] for s in seen]
    assert len(seen) == 28 and times == sorted(times, reverse=True) and len({s["id"] for s in seen}) == 28


async def test_null_fields_are_422_not_500(seeded, client, login):
    h = await login(ADMIN)
    users = (await client.get("/v1/users", headers=h)).json()
    bansal = next(u for u in users if u["phone"] == BANSAL_OWNER)
    for body in ({"role": None}, {"disabled": None}, {"shop_ids": None}):
        r = await client.patch(f"/v1/users/{bansal['id']}", headers=h, json=body)
        assert r.status_code == 422, body
    r = await client.post("/v1/users", headers=h, json={"phone": "+919000000301", "name": "C", "role": "helper",
                                                        "helper_org": " "})
    assert r.status_code == 422  # a blank org would quietly make a café helper a counter helper


async def test_count_from_a_clock_running_ahead_is_flagged(seeded, client, login):
    h = await login(SHARMA_OWNER)
    r = await client.post("/v1/stock-counts", headers=h, json={"lot_id": str(SHARMA_LOT), "counted_qty": 1,
                                                               "observed_at": _now(hours=3)})
    assert r.json()["status"] == "flagged"


async def test_wrong_codes_never_block_the_phone(seeded, client):
    """A typo at the live demo must not lock the counter out: wrong codes are refused, the right one still works."""
    phone = "+919000000105"
    for _ in range(8):
        assert (await client.post("/v1/auth/otp/verify", json={"phone": phone, "code": "000000"})).status_code == 401
    r = await client.post("/v1/auth/otp/verify", json={"phone": phone, "code": "123456"})
    assert r.status_code == 200


async def test_the_people_list_reads_scopes_once_not_per_person(seeded, client, login):
    from sqlalchemy import event

    from app.db import engine

    h = await login(ADMIN)
    seen: list[str] = []

    def count(conn, cursor, statement, *_):
        seen.append(statement)

    event.listen(engine().sync_engine, "before_cursor_execute", count)
    try:
        users = (await client.get("/v1/users", headers=h)).json()
    finally:
        event.remove(engine().sync_engine, "before_cursor_execute", count)
    assert len(users) == 15 and len(seen) <= 5, seen  # it was one more statement for every person
    by_phone = {u["phone"]: u for u in users}
    assert by_phone["+919000000101"]["shop_ids"] == [str(SHARMA)]
    assert by_phone["+919000000003"]["route_ids"] and len(by_phone["+919000000004"]["shop_ids"]) == 3
