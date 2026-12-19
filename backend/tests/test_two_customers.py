"""p69: two customers ask for same-price items, then pay one after the other (Rs 30, then Rs 20).

Prices alone can't say which Rs 10 item was whose, so the owner gets baskets to tap (words said first on the left),
never a silent pick; one tap settles both payments. Before p69 the first bill held every line, the second payment
found nothing, and both were flagged.
"""
from __future__ import annotations

from datetime import UTC, datetime, timedelta

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import CounterLine, Event, Sale
from tests.demo_ids import SHARMA, SHARMA_OWNER
from tests.test_counter import heard, pay

pytestmark = pytest.mark.db

FIVE = ["ek lays", "ek lays", "ek kurkure", "ek parle g", "ek dairy milk"]  # all Rs 10


async def _spread(seconds_apart: float) -> None:
    async with sessionmaker()() as s:
        rows = (await s.exec(select(CounterLine).where(CounterLine.shop_id == SHARMA)
                             .order_by(CounterLine.heard_at, CounterLine.position))).all()
        at = datetime.now(UTC) - timedelta(seconds=20)
        for i, line in enumerate(rows):
            line.heard_at = at + timedelta(seconds=seconds_apart * i)
        await s.commit()


async def _say(client, h, words: list[str]) -> None:
    for i, t in enumerate(words):
        await heard(client, h, t, uid=f"u{i}")
    await _spread(1)


async def _sale(sale_id: str) -> Sale:
    async with sessionmaker()() as s:
        return await s.get(Sale, __import__("uuid").UUID(sale_id))


async def _items(sale_id: str) -> list[str]:
    async with sessionmaker()() as s:
        rows = (await s.exec(select(CounterLine).where(CounterLine.sale_id == __import__("uuid").UUID(sale_id))
                             .order_by(CounterLine.heard_at, CounterLine.position))).all()
        return [r.candidates[0] for r in rows]


async def test_rs30_then_rs20_over_five_rs10_items_is_one_tap_not_two_flags(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await _say(client, h, FIVE)
    first = (await pay(client, h, 3000)).json()
    second = (await pay(client, h, 2000)).json()
    q1, q2 = first["sale"]["question"], second["sale"]["question"]
    assert first["status"] == second["status"] == "needs_answer"
    assert q1["kind"] == q2["kind"] == "split"
    # Customer 1 spoke first: the first basket is the first three items; the second bill's first basket is the rest.
    assert [b["item_id"] for b in q1["baskets"][0]["bill"]] == ["lays_10", "lays_10", "kurkure_10"]
    assert [b["item_id"] for b in q2["baskets"][0]["bill"]] == ["parle_g_10", "dairymilk_10"]
    assert len(q1["baskets"]) == len(q2["baskets"]) >= 2

    s1 = await _sale(first["sale"]["id"])
    r = await client.post(f"/v1/sales/{s1.id}/answer", headers=h, json={"item_id": "basket:0", "version": s1.version})
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "saved" and r.json()["total_paise"] == 3000
    other = await _sale(second["sale"]["id"])
    assert other.status == "saved" and other.total_paise == 2000  # the same tap settled the second payment
    assert sorted(await _items(first["sale"]["id"])) == ["kurkure_10", "lays_10", "lays_10"]
    assert sorted(await _items(second["sale"]["id"])) == ["dairymilk_10", "parle_g_10"]


async def test_the_second_customers_tap_settles_the_first_bill_too(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await _say(client, h, FIVE)
    first = (await pay(client, h, 3000)).json()
    second = (await pay(client, h, 2000)).json()
    s2 = await _sale(second["sale"]["id"])
    r = await client.post(f"/v1/sales/{s2.id}/answer", headers=h, json={"item_id": "basket:1", "version": s2.version})
    assert r.status_code == 200, r.text
    one = await _sale(first["sale"]["id"])
    assert r.json()["status"] == "saved" and one.status == "saved"
    assert one.total_paise == 3000 and r.json()["total_paise"] == 2000
    mine, theirs = set(map(str, (await _lines_of(s2.id)))), set(map(str, (await _lines_of(one.id))))
    assert mine and theirs and mine.isdisjoint(theirs)  # no item is on both bills


async def _lines_of(sale_id) -> list:
    async with sessionmaker()() as s:
        return [r.id for r in (await s.exec(select(CounterLine).where(CounterLine.sale_id == sale_id))).all()]


async def test_two_lays_on_one_line_with_three_rs10_singles(client, login, seeded):
    # "do lays" is one line of 2, then Kurkure, Parle-G and Dairy Milk: Rs 30 then Rs 20.
    h = await login(SHARMA_OWNER)
    await _say(client, h, ["do lays", "ek kurkure", "ek parle g", "ek dairy milk"])
    first = (await pay(client, h, 3000)).json()
    second = (await pay(client, h, 2000)).json()
    q1 = first["sale"]["question"]
    assert first["status"] == "needs_answer" and q1["kind"] == "split"
    assert [(b["item_id"], b["qty"]) for b in q1["baskets"][0]["bill"]] == [("lays_10", 2), ("kurkure_10", 1)]
    assert second["status"] == "needs_answer"
    s1 = await _sale(first["sale"]["id"])
    r = await client.post(f"/v1/sales/{s1.id}/answer", headers=h, json={"item_id": "basket:0", "version": s1.version})
    assert r.json()["status"] == "saved"
    assert (await _sale(second["sale"]["id"])).status == "saved"


async def test_a_basket_answer_must_name_a_basket(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await _say(client, h, FIVE)
    first = (await pay(client, h, 3000)).json()
    sid = first["sale"]["id"]
    for bad in ({"item_id": "basket:9"}, {"item_id": "lays_10"}, {"confirm": True}):
        r = await client.post(f"/v1/sales/{sid}/answer", headers=h, json=bad)
        assert r.status_code == 422, r.text


async def test_the_first_bill_is_shown_again_when_the_second_payment_pairs_with_it(client, login, seeded):
    # Its baskets and version change when the next payment pairs with it: the phone hears so, or a tap would 409.
    h = await login(SHARMA_OWNER)
    await _say(client, h, FIVE)
    first = (await pay(client, h, 3000)).json()
    async with sessionmaker()() as s:
        start = (await s.exec(select(Event.seq).order_by(Event.seq.desc()).limit(1))).first() or 0
    await pay(client, h, 2000)
    one = await _sale(first["sale"]["id"])
    async with sessionmaker()() as s:
        evs = (await s.exec(select(Event).where(Event.seq > start, Event.entity_id == str(one.id)))).all()
    assert [(e.type, e.entity_version) for e in evs] == [("sale.needs_answer", one.version)]
    assert evs[0].payload.get("question", {}).get("pair") or one.question.get("pair")
