"""Pure helpers of twin/store.py (no database)."""
from twin.store import km_from_depot, latlng_from_km
from twin.twin import Lot, RouteTwin, Shop


def test_latlng_round_trip_is_metre_accurate():
    depot = (30.3398, 76.3869)
    for x, y in [(1.0, 1.2), (4.0, 1.5), (0.6, 3.0), (0.0, 0.0)]:
        lat, lng = latlng_from_km(*depot, x, y)
        bx, by = km_from_depot(*depot, lat, lng)
        assert abs(bx - x) < 0.001 and abs(by - y) < 0.001


def test_reserved_units_are_not_at_risk():
    shops = {"a": Shop("a", "A", 0, 0, 1000)}
    lot = Lot("L", "a", "horlicks_500", "B1", qty=9, expiry_day=41)
    twin = RouteTwin("r", (0, 0), shops, [lot], {})
    assert twin.at_risk()[0]["unsold"] == 9
    lot.reserved_qty = 4
    assert twin.at_risk()[0]["unsold"] == 5


def test_the_shops_own_sales_cover_what_a_move_leaves_behind():
    """20 units, 7 sold before expiry, 13 approved to leave: nothing is at risk (it used to say 7, task 32)."""
    shops = {"a": Shop("a", "A", 0, 0, 1000)}
    lot = Lot("L", "a", "horlicks_500", "B1", qty=20, expiry_day=10)
    twin = RouteTwin("r", (0, 0), shops, [lot], {("a", "horlicks_500"): 0.7})
    assert twin.at_risk()[0]["unsold"] == 13
    lot.reserved_qty = 5
    assert twin.at_risk()[0]["unsold"] == 8
    lot.reserved_qty = 13
    assert twin.at_risk() == []
