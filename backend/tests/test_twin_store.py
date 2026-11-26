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
