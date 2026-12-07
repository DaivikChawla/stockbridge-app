"""The demo seed is set in Bengaluru, Jayanagar to JP Nagar (ADR-021, task c2). Pure: no database needed.

The database seed itself (`app.seed.load.load_demo`) runs in the Postgres tests (`test_seed_twin.py`).
"""
from app.seed import demo_data
from app.seed.load import (
    DEMO_PHONES,
    DEPOT,
    DISTRIBUTOR_ID,
    EXTRA_SHOPS,
    NEW_SHOPS,
    ROUTE_ID,
    ROUTE_NAME,
    SHOP_INFO,
    SHOP_ORDER,
    STAFF,
    owner_phone,
    sid,
)
from twin.store import latlng_from_km

# Jayanagar (north) to JP Nagar (south), with BTM 2nd Stage on the east edge.
LAT, LNG = (12.89, 12.945), (77.56, 77.62)
OLD_PLACES = ("patiala", "punjab", "tripuri", "leela bhawan", "rajpura", "sanauri", "sirhind", "ludhiana")


def _inside(lat: float, lng: float) -> bool:
    return LAT[0] <= lat <= LAT[1] and LNG[0] <= lng <= LNG[1]


def test_depot_and_every_shop_sit_between_jayanagar_and_jp_nagar():
    assert _inside(*DEPOT)
    xy = [(s.id, s.x, s.y) for s in demo_data.SHOPS] + [(k, x, y) for k, _, x, y, _ in EXTRA_SHOPS + NEW_SHOPS]
    assert [k for k, *_ in xy] == SHOP_ORDER and set(SHOP_ORDER) == set(SHOP_INFO)
    for key, x, y in xy:
        assert _inside(*latlng_from_km(*DEPOT, x, y)), key
        assert SHOP_INFO[key][1].endswith(", Bengaluru"), key


def test_no_patiala_names_are_left_in_what_people_see():
    seen = [ROUTE_NAME, demo_data.build().route_name]
    seen += [s.name for s in demo_data.SHOPS] + [n for _, n, *_ in EXTRA_SHOPS + NEW_SHOPS]
    seen += [f"{addr} {owner}" for _, addr, _, owner in SHOP_INFO.values()]
    seen += [f"{name} {org or ''}" for _, name, _, _, org in STAFF]
    for text in seen:
        assert not any(p in text.lower() for p in OLD_PLACES), text
    assert "Jayanagar to JP Nagar" in ROUTE_NAME


def test_ids_phones_and_the_agent_story_are_unchanged():
    # Kept on purpose: new slugs would strand the old demo rows and signed-in phones on the next reset.
    assert DISTRIBUTOR_ID == sid("distributor", "gupta-patiala") and ROUTE_ID == sid("route", "patiala-4")
    assert [owner_phone(i) for i in (1, 2, 9)] == ["+919000000101", "+919000000102", "+919000000109"]
    assert [p for _, _, p, _, _ in STAFF] == ["+919000000001", "+919000000002", "+919000000003", "+919000000004"]
    # Positions and budgets drive the planner: the story (who gives, who takes, how many) must not move.
    assert [(s.id, s.x, s.y, s.weekly_budget, s.spent_this_week) for s in demo_data.SHOPS] == [
        ("sharma", 1.0, 1.2, 6000, 0), ("bansal", 2.1, 0.8, 8000, 6240), ("school", 2.6, 2.0, 5000, 0),
        ("gill", 3.5, 0.4, 7000, 0), ("arora", 4.0, 1.5, 6000, 0), ("verma", 0.6, 3.0, 9000, 0),
        ("sethi", 1.4, 3.6, 6000, 0), ("kaur", 3.0, 3.2, 5000, 0)]
    assert {lang for _, _, langs, _ in SHOP_INFO.values() for lang in langs} <= {"en", "hi"}
    # Owner phones follow SHOP_ORDER; the three demo phones open in English (ADR-020).
    assert [SHOP_ORDER.index(k) + 1 for k in DEMO_PHONES] == [1, 2, 3]
    assert all(SHOP_INFO[k][2][0] == "en" for k in DEMO_PHONES)
