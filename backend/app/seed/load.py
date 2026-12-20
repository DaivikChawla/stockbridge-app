"""Load the Bengaluru demo route (Jayanagar to JP Nagar) into the database (synthetic data).

    uv run python -m app.seed.load            # uses DATABASE_URL; today = the real date (IST)
    uv run python -m app.seed.load --today 2026-12-12

Also behind POST /v1/demo/reset. Re-running replaces the demo distributor's rows; ids are deterministic
(UUIDv5), so signed-in demo phones keep working across resets. Route rows are updated in place, so their
event cursor keeps counting up.

What's in it: 1 distributor, 1 route, 11 shops, 18 active SKUs, the prototype's 17 lots with expiry dates relative to
the reset day (DEMO_SCRIPT), a few long-dated lots at the two extra shops, 14 days of sales history that
reproduces the prototype's selling rates, consents, and users for every role. Everything is synthetic:
`distributor.is_synthetic` is true and the apps show a "Synthetic data" tag.
"""
from __future__ import annotations

import argparse
import asyncio
import uuid
from datetime import date, datetime, time, timedelta

from sqlalchemy import delete
from sqlmodel import SQLModel, select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.models.base import utcnow
from app.models.enums import Role
from app.models.tables import (
    AppUser,
    Batch,
    CatalogueItem,
    Consent,
    DeviceToken,
    Distributor,
    Event,
    KhataEntry,
    Lot,
    ReorderSuggestion,
    Route,
    Sale,
    SaleLine,
    Shop,
    UserScope,
)
from app.seed import demo_data
from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import EXTRA_ITEMS, LIVE_EXTRAS, LOCAL_NAMES
from app.writes import EventDraft, append_events
from twin.store import IST, latlng_from_km, route_today

NS = uuid.UUID("6b9f6a52-4e8f-4f0e-9a43-5d1f2c6c7e01")


def sid(kind: str, key: str) -> uuid.UUID:
    """Deterministic id for a seeded row."""
    return uuid.uuid5(NS, f"{kind}:{key}")


# The id slugs are kept from the first (Patiala) seed on purpose: a new slug would make the next reset create a second
# demo tenant and strand the old rows and the signed-in demo phones. Nobody sees them.
DISTRIBUTOR_ID = sid("distributor", "gupta-patiala")
ROUTE_ID = sid("route", "patiala-4")
DEPOT = (12.898500, 77.570000)  # Bengaluru, JP Nagar 6th Phase (synthetic depot)

# Shop details for the 8 prototype shops (positions come from demo_data) and 2 more on the route.
SHOP_INFO = {
    "sharma": ("mart", "JP Nagar 3rd Phase, Bengaluru", ["en", "hi"], "Ravi Kumar"),
    "bansal": ("provision store", "JP Nagar 4th Phase, Bengaluru", ["en", "hi"], "Manjunath Gowda"),
    "school": ("provision store", "JP Nagar 2nd Phase, Bengaluru", ["en", "hi"], "Farooq Ahmed"),
    "gill": ("provision store", "Dollars Colony, JP Nagar 4th Phase, Bengaluru", ["en"], "Venkatesh Murthy"),
    "arora": ("kirana", "Bannerghatta Road, near JP Nagar 2nd Phase, Bengaluru", ["hi", "en"], "Mahaveer Jain"),
    "verma": ("kirana", "Jayanagar 7th Block, Bengaluru", ["hi", "en"], "Basavaraj Patil"),
    "sethi": ("kirana", "Jayanagar 4th Block, Bengaluru", ["en", "hi"], "Suresh Reddy"),
    "kaur": ("provision store", "Jayanagar 4th T Block, Bengaluru", ["en"], "Kavitha Rao"),
    "dhillon": ("kirana", "BTM 2nd Stage, off Bannerghatta Road, Bengaluru", ["en"], "Shivakumar B"),
    "goyal": ("mart", "Jayanagar 3rd Block, Bengaluru", ["hi", "en"], "Sanjay Agarwal"),
    "nayak": ("provision store", "JP Nagar 5th Phase, Bengaluru", ["en", "hi"], "Prakash Nayak"),
}
EXTRA_SHOPS = [  # (key, name, x km, y km, weekly budget ₹)
    ("dhillon", "Balaji Kirana", 4.6, 2.6, 5000),
    ("goyal", "Brindavan Super Mart", 0.2, 4.4, 10000),
]
# A shop the JanAI Café helper has not set up yet (beat F8, task 31): not onboarded, no consents, no stock, no sales.
# Without the data-use consent it stays out of the twin, so the agent's story is unchanged.
NEW_SHOPS = [("nayak", "Sri Venkateshwara Provisions", 2.0, 2.8, 5000)]
NOT_ONBOARDED = {k for k, *_ in NEW_SHOPS}
# Long-dated stock at the extra shops: beyond the 90-day horizon, so the agent's story is unchanged.
EXTRA_LOTS = [  # (key, shop, item, batch, qty, expiry offset days)
    ("X1", "dhillon", "tata_tea_premium_250", "TT2611", 12, 200),
    ("X2", "dhillon", "fortune_soya_1l", "FS1108", 10, 150),
    ("X3", "dhillon", "clinic_plus_2", "CP0921", 96, 600),
    ("X4", "goyal", "bisleri_1l", "BW1123", 24, 300),
    ("X5", "goyal", "harpic_500", "HP0730", 6, 400),
    ("X6", "goyal", "good_knight_refill", "GK0615", 8, 500),
    ("X7", "goyal", "parachute_100", "PC1002", 10, 300),
    # p86: Sri Sai (the counter on the demo S24) stocks every live catalogue item, so its Stock tab lists all 31 and a
    # counter sale of a new item has a lot to come off. All dated past the 90-day horizon, so the agent's story holds.
    ("S1", "sharma", "amul_butter_100", "AB2601", 10, 150),
    ("S2", "sharma", "amul_taaza_500", "AT2602", 12, 120),
    ("S3", "sharma", "md_dahi_400", "MD2603", 6, 110),
    ("S4", "sharma", "aashirvaad_atta_5kg", "AA2604", 6, 160),
    ("S5", "sharma", "fortune_soya_1l", "FS2605", 8, 240),
    ("S6", "sharma", "tata_sampann_toor_1kg", "TS2606", 8, 250),
    ("S7", "sharma", "india_gate_basmati_1kg", "IG2607", 6, 400),
    ("S8", "sharma", "everest_garam_masala_100", "EG2608", 6, 330),
    ("S9", "sharma", "mdh_chana_masala_100", "MC2609", 6, 330),
    ("S10", "sharma", "haldiram_bhujia_200", "HB2610", 10, 150),
    ("S11", "sharma", "parachute_100", "PA2611", 10, 450),
    ("S12", "sharma", "vim_bar_10", "VB2612", 20, 600),
    ("S13", "sharma", "harpic_500", "HP2613", 4, 600),
    ("S14", "sharma", "maggi_56", "M2614", 6, 240),
    ("S15", "sharma", "bournvita_500", "BV2615", 4, 330),
    ("S16", "sharma", "dettol_75", "DT2616", 8, 800),
    ("S17", "sharma", "colgate_100", "CG2617", 6, 600),
    ("S18", "sharma", "kurkure_10", "K2618", 20, 110),
    ("S19", "sharma", "kissan_jam_200", "KJ2619", 4, 330),
]
EXTRA_RATES = [("dhillon", "tata_tea_premium_250", 0.30), ("dhillon", "fortune_soya_1l", 0.25),
               ("dhillon", "clinic_plus_2", 2.0), ("goyal", "bisleri_1l", 1.5), ("goyal", "harpic_500", 0.10),
               ("goyal", "good_knight_refill", 0.15), ("goyal", "parachute_100", 0.20),
               # p86: Sri Sai's pace for its new lines, so each one reads "sells in time" on the Stock tab.
               ("sharma", "amul_butter_100", 0.3), ("sharma", "amul_taaza_500", 1.0), ("sharma", "md_dahi_400", 0.3),
               ("sharma", "aashirvaad_atta_5kg", 0.1), ("sharma", "fortune_soya_1l", 0.15),
               ("sharma", "tata_sampann_toor_1kg", 0.15), ("sharma", "india_gate_basmati_1kg", 0.1),
               ("sharma", "everest_garam_masala_100", 0.1), ("sharma", "mdh_chana_masala_100", 0.1),
               ("sharma", "haldiram_bhujia_200", 0.3), ("sharma", "parachute_100", 0.2), ("sharma", "vim_bar_10", 0.5),
               ("sharma", "harpic_500", 0.1), ("sharma", "maggi_56", 0.2), ("sharma", "colgate_100", 0.2),
               ("sharma", "kurkure_10", 1.0), ("sharma", "kissan_jam_200", 0.1),
               # Slow enough that Sri Sai's own shelf covers its demand, so it never becomes a home for the Bournvita or
               # Dettol the agent moves in the story.
               ("sharma", "bournvita_500", 0.02), ("sharma", "dettol_75", 0.02)]

# p112 (Amogh's ask): Sri Sai's khata opens with a few customers already on it, so the Khata screen and the money
# owed show real use on the demo phone. Synthetic first names only, never a phone number. Amounts in rupees;
# positive = given on credit, negative = paid back. (customer, rupees, days ago, hour, minute, source)
DEMO_KHATA = [
    ("Lakshmi akka", 240, 12, 10, 30, "tap"),
    ("Manju, tea stall", 300, 11, 8, 15, "tap"),
    ("Fathima", 450, 10, 18, 40, "voice"),
    ("Lakshmi akka", -240, 8, 11, 5, "tap"),
    ("Manju, tea stall", -300, 7, 9, 0, "tap"),
    ("Raju, auto stand", 120, 6, 19, 20, "voice"),
    ("Fathima", -200, 5, 17, 45, "tap"),
    ("Lakshmi akka", 185, 3, 10, 10, "tap"),
    ("Raju, auto stand", 60, 2, 20, 5, "tap"),
    ("Venkatesh sir", 90, 1, 9, 35, "voice"),
]
KHATA_SHOP = "sharma"
# p115: two orders Sri Sai already sent to the distributor (the Distributors screen's order history). Van days in the
# past, so the Reorder screen still makes this week's suggestion. (days ago, [(item, qty)])
DEMO_PAST_ORDERS = [
    (10, [("parle_g_10", 30), ("maggi_14", 20), ("surf_10", 12), ("lays_10", 20)]),
    (3, [("goodday_10", 12), ("dairymilk_10", 20), ("tata_salt_1kg", 10)]),
]


STAFF = [  # (key, name, phone, role, helper_org)
    ("admin", "Nanda Kumar", "+919000000001", Role.distributor_admin, None),
    ("accountant", "Priya Nair", "+919000000002", Role.accountant, None),
    ("driver", "Imran Pasha", "+919000000003", Role.delivery_partner, None),
    ("cafe_helper", "Shalini M", "+919000000004", Role.helper, "JanAI Café, Jayanagar 9th Block"),
]
ROUTE_NAME = "Route 4, Jayanagar to JP Nagar"
CAFE_HELPER_SHOPS = ["dhillon", "goyal", "nayak"]
DEMO_PHONES = ["sharma", "bansal", "school"]  # the shops on the demo phones get mic + notification consent
TEXT_VERSION = {"microphone": "mic-v1", "notification_access": "notif-v1", "data_use": "data-v1"}
SHOP_ORDER = [s.id for s in demo_data.SHOPS] + [k for k, *_ in EXTRA_SHOPS] + [k for k, *_ in NEW_SHOPS]


def owner_phone(i: int) -> str:
    return f"+9190000001{i:02d}"


def _sale_history(today: date, window: int, rates: list[tuple[str, str, float]],
                  mrp: dict[str, int]) -> tuple[list[Sale], list[SaleLine]]:
    """Synthetic sales spread over the window whose totals give each (shop, item) the target rate."""
    by_shop_day: dict[tuple[str, int], list[tuple[str, int]]] = {}
    for shop, item, rate in rates:
        units = round(rate * window)
        for d in range(window):
            n = (d + 1) * units // window - d * units // window
            if n:
                by_shop_day.setdefault((shop, d), []).append((item, n))
    sales, lines = [], []
    for (shop, d), its in sorted(by_shop_day.items()):
        day = today - timedelta(days=window - d)
        sale_id = sid("sale", f"{shop}:{d}")
        total = sum(mrp[i] * n for i, n in its)
        sales.append(Sale(id=sale_id, distributor_id=DISTRIBUTOR_ID, shop_id=sid("shop", shop), mode="manual",
                          status="saved", paid_paise=total, total_paise=total, payment_source="simulated_upi",
                          parser="tiles", checksum_result="match",
                          client_created_at=datetime.combine(day, time(11, 0), tzinfo=IST),
                          idempotency_key=sid("sale-key", f"{shop}:{d}"), created_by_user_id=sid("user", shop)))
        for item, n in its:
            lines.append(SaleLine(id=sid("sale-line", f"{shop}:{d}:{item}"), distributor_id=DISTRIBUTOR_ID,
                                  sale_id=sale_id, shop_id=sid("shop", shop), item_id=item, qty=n,
                                  unit_price_paise=mrp[item]))
    return sales, lines


def seeded_user_ids() -> frozenset[uuid.UUID]:
    """The demo route's own accounts: the office staff and every shop owner the seed makes."""
    return frozenset(sid("user", key) for key in [k for k, *_ in STAFF] + SHOP_ORDER)


async def clear_demo(session: AsyncSession) -> None:
    """Delete the demo distributor's rows, children first. Distributor and route rows stay (updated in place)."""
    for table in reversed(SQLModel.metadata.sorted_tables):
        if table.name in ("distributor", "route") or "distributor_id" not in table.c:
            continue
        await session.exec(delete(table).where(table.c.distributor_id == DISTRIBUTOR_ID))
    # The deleted rows may still sit in the session's identity map (e.g. the admin calling reset): drop them,
    # so the re-inserted rows with the same ids don't clash.
    for obj in list(session.sync_session.identity_map.values()):
        if getattr(obj, "__tablename__", None) not in ("distributor", "route"):
            session.expunge(obj)


class SeedRefused(RuntimeError):
    """The database is not a demo database: nothing was deleted or written."""


async def check_demo_target(session: AsyncSession) -> Distributor | None:
    """Refuse before any deletion unless the target is safe (task 31): the demo tenant, if present, must be marked
    synthetic; a first-time seed (no demo tenant yet) only into a database with no real (non-synthetic) tenant."""
    dist = await session.get(Distributor, DISTRIBUTOR_ID)
    if dist is not None and not dist.is_synthetic:
        raise SeedRefused("The demo distributor's row is not marked synthetic; refusing to clear it.")
    if dist is None:
        real = (await session.exec(select(Distributor.id).where(Distributor.is_synthetic.is_(False)))).first()
        if real is not None:
            raise SeedRefused("This database holds a real (non-synthetic) distributor; refusing a first-time demo seed.")
    return dist


async def load_demo(session: AsyncSession, today: date | None = None, *, with_books: bool = False) -> dict[str, int]:
    """Replace the demo data. The caller commits (and, in the API, holds every route lock).

    `with_books` adds Sri Sai's opening khata (p112) and two orders it sent before (p115). The demo reset and the command line turn it on; the tests'
    seed leaves it off, so their khata checks start from an empty book."""
    dist = await check_demo_target(session)
    if today is None:
        existing = await session.get(Route, ROUTE_ID)
        today = route_today(existing) if existing and existing.twin_today else date.today()
    # Phones stay registered for push across a reset (the user ids are deterministic): keep their tokens.
    kept_tokens = [(t.id, t.user_id, t.token, t.app, t.platform, t.created_at, t.last_seen_at) for t in (await session.exec(
        select(DeviceToken).where(DeviceToken.distributor_id == DISTRIBUTOR_ID))).all()]
    await clear_demo(session)

    # 28-day selling-rate window: slow movers (a jar of Horlicks a fortnight) need more than 14 days of
    # history to show a rate, and with whole units this window reproduces the prototype's rates exactly.
    policy = {"return_window_days": 30, "min_sell_days": 7, "lead_days": 2, "clearance_discount": 0.6,
              "rate_window_days": 28, "horizon_days": 90}
    if dist is None:
        dist = Distributor(id=DISTRIBUTOR_ID, name="Nandi Distributors", city="Bengaluru")
    dist.name, dist.city = "Nandi Distributors", "Bengaluru"
    dist.gstin, dist.policy, dist.is_synthetic = None, policy, True
    dist.doc_seq = {"CN": 101, "INV": 101, "CLR": 101, "CLM": 101}
    session.add(dist)
    await session.flush()

    route = await session.get(Route, ROUTE_ID)
    if route is None:
        route = Route(id=ROUTE_ID, distributor_id=DISTRIBUTOR_ID, name=ROUTE_NAME, depot_lat=DEPOT[0],
                      depot_lng=DEPOT[1])
    route.name, route.depot_lat, route.depot_lng = ROUTE_NAME, DEPOT[0], DEPOT[1]
    route.visit_days, route.twin_today = [2, 4], today  # Tue and Thu
    session.add(route)
    await session.flush()

    # Users first (shops reference the café helper).
    users: dict[str, AppUser] = {}
    for key, name, phone, role, org in STAFF:
        users[key] = AppUser(id=sid("user", key), distributor_id=DISTRIBUTOR_ID, phone=phone, name=name,
                             role=role, helper_org=org, locale="en")
    for i, key in enumerate(SHOP_ORDER, start=1):
        _, _, langs, owner = SHOP_INFO[key]
        users[key] = AppUser(id=sid("user", key), distributor_id=DISTRIBUTOR_ID, phone=owner_phone(i), name=owner,
                             role=Role.shop_owner, locale=langs[0])
    session.add_all(users.values())
    await session.flush()

    shop_specs = [(s.id, s.name, s.x, s.y, s.weekly_budget, s.spent_this_week) for s in demo_data.SHOPS]
    shop_specs += [(k, n, x, y, b, 0) for k, n, x, y, b in EXTRA_SHOPS + NEW_SHOPS]
    for key, name, x, y, budget, spent in shop_specs:
        stype, addr, langs, _ = SHOP_INFO[key]
        lat, lng = latlng_from_km(DEPOT[0], DEPOT[1], x, y)
        session.add(Shop(id=sid("shop", key), distributor_id=DISTRIBUTOR_ID, route_id=ROUTE_ID, name=name,
                         shop_type=stype, address=addr, lat=lat, lng=lng, languages=langs,
                         weekly_budget_paise=budget * 100, spent_this_week_paise=spent * 100,
                         onboarded_at=None if key in NOT_ONBOARDED else
                         datetime.combine(today - timedelta(days=30), time(10, 0), tzinfo=IST),
                         assisted_by_user_id=users["cafe_helper"].id
                         if key in CAFE_HELPER_SHOPS and key not in NOT_ONBOARDED else None))
    await session.flush()

    scopes = [UserScope(id=sid("scope", f"{k}:{k}"), distributor_id=DISTRIBUTOR_ID, user_id=users[k].id,
                        shop_id=sid("shop", k)) for k in SHOP_ORDER]
    scopes.append(UserScope(id=sid("scope", "driver"), distributor_id=DISTRIBUTOR_ID, user_id=users["driver"].id,
                            route_id=ROUTE_ID))
    scopes += [UserScope(id=sid("scope", f"cafe:{k}"), distributor_id=DISTRIBUTOR_ID,
                         user_id=users["cafe_helper"].id, shop_id=sid("shop", k)) for k in CAFE_HELPER_SHOPS]
    session.add_all(scopes)

    items = []
    for it in ITEMS:
        mrp = it.price * 100  # the demo story's prices (LIVE_MRP_PAISE lists today's printed MRPs where they differ)
        items.append(CatalogueItem(distributor_id=DISTRIBUTOR_ID, id=it.id, name=it.name, pack=it.pack,
                                   category=it.category, mrp_paise=mrp,
                                   unit_cost_paise=round(it.unit_cost * mrp / it.price),
                                   shelf_life_days=it.shelf_life_days, aliases=list(it.aliases)))
    for it in EXTRA_ITEMS:
        items.append(CatalogueItem(distributor_id=DISTRIBUTOR_ID, id=it.id, name=it.name, pack=it.pack,
                                   category=it.category, mrp_paise=it.mrp_paise, unit_cost_paise=it.unit_cost_paise,
                                   shelf_life_days=it.shelf_life_days, aliases=list(it.aliases),
                                   active=it.id in LIVE_EXTRAS))
    for c in items:
        c.local_names = {"en": [f"{c.name} {c.pack}"], **LOCAL_NAMES[c.id]}
    session.add_all(items)
    await session.flush()
    shelf = {c.id: c.shelf_life_days for c in items}
    mrp = {c.id: c.mrp_paise for c in items}

    lot_specs = [(lt.id, lt.shop_id, lt.item_id, lt.batch, lt.qty, lt.expiry_day) for lt in demo_data.LOTS]
    lot_specs += EXTRA_LOTS
    # Stock last changed when the seed ran (real time, not the pinned demo day), so a stock count made on a
    # phone from now on applies, and one observed before the reset is flagged.
    onboarded = utcnow() - timedelta(minutes=5)
    batches: dict[tuple[str, str], Batch] = {}
    for key, shop, item, code, qty, offset in lot_specs:
        if (item, code) not in batches:
            expiry = today + timedelta(days=offset)
            batches[(item, code)] = Batch(id=sid("batch", f"{item}:{code}"), distributor_id=DISTRIBUTOR_ID,
                                          item_id=item, batch_code=code, expiry_on=expiry,
                                          mfg_on=min(today, expiry - timedelta(days=shelf[item])))
    session.add_all(batches.values())
    await session.flush()
    # p87: opening stock has been on the shelf since the shops joined (a month back), so none of it counts as a new
    # item; only stock added from now on (Excel, voice note, bill photo, by hand) does.
    shelved = utcnow() - timedelta(days=30)
    lots = [Lot(id=sid("lot", key), distributor_id=DISTRIBUTOR_ID, shop_id=sid("shop", shop),
                batch_id=batches[(item, code)].id, qty=qty, source="opening", stock_changed_at=onboarded,
                created_at=shelved)
            for key, shop, item, code, qty, _ in lot_specs]
    session.add_all(lots)

    consents = []
    granted = datetime.combine(today - timedelta(days=30), time(10, 30), tzinfo=IST)
    for key in (k for k in SHOP_ORDER if k not in NOT_ONBOARDED):  # the new shop's owner consents during setup
        kinds = ["data_use"] + (["microphone", "notification_access"] if key in DEMO_PHONES else [])
        for kind in kinds:
            consents.append(Consent(id=sid("consent", f"{key}:{kind}"), distributor_id=DISTRIBUTOR_ID,
                                    shop_id=sid("shop", key), user_id=users[key].id, kind=kind,
                                    text_version=TEXT_VERSION[kind], locale=users[key].locale,
                                    granted_at=granted,
                                    assisted_by_user_id=users["cafe_helper"].id if key in CAFE_HELPER_SHOPS else None))
    session.add_all(consents)
    await session.flush()

    sales, lines = _sale_history(today, policy["rate_window_days"], demo_data.RATES + EXTRA_RATES, mrp)
    session.add_all(sales)
    await session.flush()
    session.add_all(lines)
    user_ids = {u.id for u in users.values()}
    session.add_all([DeviceToken(id=tid, distributor_id=DISTRIBUTOR_ID, user_id=uid, token=tok, app=app,
                                 platform=plat, created_at=created, last_seen_at=seen)
                     for tid, uid, tok, app, plat, created, seen in kept_tokens if uid in user_ids])
    await session.flush()
    khata = []
    if with_books:
        khata = [KhataEntry(id=sid("khata", f"{KHATA_SHOP}:{i}"), distributor_id=DISTRIBUTOR_ID,
                            shop_id=sid("shop", KHATA_SHOP), customer_label=who, amount_paise=rupees * 100,
                            noted_at=datetime.combine(today - timedelta(days=ago), time(hh, mm), tzinfo=IST),
                            source=src, created_by_user_id=users[KHATA_SHOP].id)
                 for i, (who, rupees, ago, hh, mm, src) in enumerate(DEMO_KHATA)]
        session.add_all(khata)
        by_id = {c.id: c for c in items}
        for n, (ago, order) in enumerate(DEMO_PAST_ORDERS):
            order_lines = [{"item_id": i, "name": f"{by_id[i].name} {by_id[i].pack}", "qty": q,
                      "unit_price_paise": by_id[i].unit_cost_paise, "amount_paise": q * by_id[i].unit_cost_paise,
                      "source": "fresh", "lot_id": None, "days_of_cover": None, "reason": ""} for i, q in order]
            session.add(ReorderSuggestion(id=sid("reorder", f"{KHATA_SHOP}:{n}"), distributor_id=DISTRIBUTOR_ID,
                                          shop_id=sid("shop", KHATA_SHOP), for_on=today - timedelta(days=ago),
                                          lines=order_lines,
                                          budget_left_paise=sum(ln["amount_paise"] for ln in order_lines),
                                          status="sent"))
        await session.flush()
    books = {"khata_entries": len(khata), "past_orders": len(DEMO_PAST_ORDERS)} if with_books else {}
    return {"distributors": 1, "routes": 1, "shops": len(shop_specs), "users": len(users),
            "catalogue_items": len(ITEMS) + len(LIVE_EXTRAS), "batches": len(batches), "lots": len(lots), "consents": len(consents),
            "sales": len(sales), "sale_lines": len(lines), **books}


async def reset_event(session: AsyncSession, route: Route) -> EventDraft:
    """`demo.reset` reaches the dashboard, the driver and every shop on the route, so all of them drop caches."""
    shop_ids = (await session.exec(select(Shop.id).where(Shop.route_id == route.id))).all()
    return EventDraft(type="demo.reset", entity="route", entity_id=str(route.id),
                      audiences=[f"route:{route.id}", f"delivery:{route.id}", *(f"shop:{s}" for s in shop_ids)])


async def _main(today: date | None) -> None:
    from app.config import get_settings
    from app.db import dispose, sessionmaker
    if not get_settings().demo_mode:
        raise SystemExit("Refusing: DEMO_MODE is not true for this database's settings.")
    async with sessionmaker()() as session:
        counts = await load_demo(session, today, with_books=True)
        route = (await session.exec(select(Route).where(Route.id == ROUTE_ID))).one()
        append_events(session, None, route, [await reset_event(session, route)])
        await session.commit()
    await dispose()
    print("Seeded the Bengaluru demo route (synthetic):", ", ".join(f"{k} {v}" for k, v in counts.items()))


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--today", type=date.fromisoformat, help="pin the demo's today (default: the real date, IST)")
    args = ap.parse_args()
    try:
        asyncio.run(_main(args.today or datetime.now(IST).date()))
    except SeedRefused as e:
        raise SystemExit(f"Refusing: {e}") from None


__all__ = ["load_demo", "clear_demo", "check_demo_target", "SeedRefused", "DISTRIBUTOR_ID", "ROUTE_ID", "sid", "Event"]
