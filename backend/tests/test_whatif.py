"""What-if (prompt 29): the dry run's arithmetic on a small hand-built route, and its endpoint is read-only."""
from __future__ import annotations

import pytest

from twin.twin import Lot, RouteTwin, Shop
from twin.whatif import Scenario, what_if

ITEM = "horlicks_500"


def _twin(days: int = 40, reserved: int = 0) -> RouteTwin:
    shops = {s: Shop(s, s.title(), x, 0.0, 100_000) for s, x in (("slow", 0.0), ("fast", 1.0), ("mid", 2.0))}
    lots = [Lot("L1", "slow", ITEM, "B1", 30, days, reserved_qty=reserved)]
    rates = {("slow", ITEM): 0.25, ("fast", ITEM): 2.0, ("mid", ITEM): 0.5}
    return RouteTwin("Test route", (0.0, 0.0), shops, lots, rates)


def _check(res) -> None:
    for o in res.lots:
        assert o.moved + o.claimed + o.lost == o.without
        assert min(o.moved, o.claimed, o.lost) >= 0
        assert sum(o.receivers.values()) + o.approved == o.moved  # planned moves plus what was already approved
        assert 0 <= o.simulated_approved <= o.approved


def test_without_and_with_the_agent():
    res = what_if(_twin(), Scenario())
    _check(res)
    (o,) = res.lots
    assert o.without == 20  # 30 on the shelf, 0.25 a day for 40 days sells 10
    assert o.moved > 0 and o.receivers and "slow" not in o.receivers
    assert o.claimed == 0


def test_demand_down_raises_what_would_expire():
    base = what_if(_twin(), Scenario()).lots[0]
    down = what_if(_twin(), Scenario(demand_pct=-50)).lots[0]
    assert down.without > base.without


def test_a_late_van_turns_a_move_into_a_claim():
    # 8 days left: moving is fine with a 0-day wait (min sell days 7) but not when the van is 3 days late.
    on_time = what_if(_twin(days=10), Scenario())
    late = what_if(_twin(days=10), Scenario(delay_days=3))
    _check(on_time)
    _check(late)
    assert late.lots[0].claimed > 0 and late.lots[0].moved == 0


def test_a_closed_shop_takes_nothing_and_gives_nothing():
    res = what_if(_twin(), Scenario(closed_shop_id="fast"))
    _check(res)
    assert "fast" not in res.lots[0].receivers
    held = what_if(_twin(), Scenario(closed_shop_id="slow"))
    _check(held)
    assert held.lots[0].without == 30 and held.lots[0].moved == 0  # the van can't pick up at a closed shop


def test_a_closed_shop_cant_send_what_was_already_approved():
    res = what_if(_twin(reserved=10), Scenario(closed_shop_id="slow"))
    _check(res)
    assert res.lots[0].moved == 0


def test_a_receiver_that_cant_sell_it_all_keeps_only_what_it_sells():
    t = _twin()
    t.rates[("fast", ITEM)] = 0.6  # sells some of it, with the van's two days lost
    res = what_if(t, Scenario(delay_days=4), excluded={("mid", ITEM)})
    _check(res)
    o = res.lots[0]
    assert sum(o.receivers.values()) == o.moved


def test_a_van_too_late_for_approved_stock_saves_none_of_it():
    res = what_if(_twin(days=10, reserved=10), Scenario(delay_days=7))
    _check(res)
    assert res.lots[0].moved == 0


def test_units_already_approved_count_once():
    res = what_if(_twin(reserved=25), Scenario())
    _check(res)
    assert res.lots[0].moved <= res.lots[0].without


def test_approved_on_a_simulated_yes_is_counted_apart():
    res = what_if(_twin(reserved=8), Scenario(), simulated_reserved={"L1": 5})
    _check(res)
    (o,) = res.lots
    assert o.approved == 8 and o.simulated_approved == 5  # 3 real, 5 Simulated
    full = what_if(_twin(reserved=8), Scenario(), simulated_reserved={"L1": 50})
    assert full.lots[0].simulated_approved == full.lots[0].approved  # never more than was approved
    late = what_if(_twin(days=10, reserved=10), Scenario(delay_days=7), simulated_reserved={"L1": 10})
    assert late.lots[0].approved == late.lots[0].simulated_approved == 0  # nothing credited, nothing to label


def test_remembered_no_is_respected():
    res = what_if(_twin(), Scenario(), excluded={("fast", ITEM), ("mid", ITEM)})
    _check(res)
    assert res.lots[0].moved == 0


@pytest.mark.db
async def test_what_if_endpoint_writes_nothing(seeded, client, login):
    from sqlalchemy import func
    from sqlmodel import select

    from app.db import sessionmaker
    from app.models.tables import AuditEvent, Event, Move
    from tests.demo_ids import ADMIN, ROUTE_ID, SHARMA

    async def counts():
        async with sessionmaker()() as s:
            return [(await s.exec(select(func.count()).select_from(m))).one() for m in (Move, Event, AuditEvent)]

    admin = await login(ADMIN)
    before = await counts()
    r = await client.post(f"/v1/routes/{ROUTE_ID}/what-if", headers=admin,
                          json={"demand_pct": -20, "delay_days": 1, "closed_shop_id": str(SHARMA)})
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["lots"] and body["synthetic"] is True and body["lead_days"] >= 1
    for lot in body["lots"]:
        assert lot["moved_qty"] + lot["claim_qty"] + lot["lost_qty"] == lot["without_qty"]
    assert await counts() == before
    bad = await client.post(f"/v1/routes/{ROUTE_ID}/what-if", headers=admin,
                            json={"closed_shop_id": "00000000-0000-0000-0000-000000000000"})
    assert bad.status_code == 422
