"""Demo seed v2 (task 31): every DEMO_SCRIPT beat happens on cue from a reset, and a reset is repeatable.

If one of these fails, either the seed moved or the script's numbers are wrong: fix them together.
"""
from __future__ import annotations

import pytest
from sqlalchemy import text
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import Document, Move, Request, Shop
from app.seed import demo_data
from app.seed.load import DISTRIBUTOR_ID, sid
from tests import agent_helpers as h
from tests.demo_ids import ADMIN

pytestmark = pytest.mark.db

SRI_SAI, MANJUNATHA, NEW_HIRA = sid("shop", "sharma"), sid("shop", "bansal"), sid("shop", "school")
MAHAVEER, SRI_LAKSHMI = sid("shop", "arora"), sid("shop", "gill")


def _item(r: Request) -> str:
    return r.message_params["item_id"]


def _asked(reqs: list[Request]) -> set[tuple[str, object, str, int]]:
    return {(r.kind, r.shop_id, _item(r), r.qty) for r in reqs}


async def test_counter_lines_ask_about_surf_first():
    # "Ek Surf, ek Good Day de do", ₹30: the one-tap question is about Surf (DEMO_SCRIPT 0:38).
    assert demo_data.SAMPLE_SALES[1] == ("ek surf ek good day de do", 30)


async def test_every_demo_beat_happens_on_cue(seeded, client, login):
    async with sessionmaker()() as s:
        manjunatha = await s.get(Shop, MANJUNATHA)
        assert (manjunatha.spent_this_week_paise, manjunatha.weekly_budget_paise) == (624_000, 800_000)

    cid = await h.start(client, login)
    trace = await h.trace_text(cid)
    assert "₹5,018" in trace or "5018" in trace.replace(",", ""), trace  # Synthetic, 5 lots at risk
    assert "Won't move Bread 400 g at Sri Sai Super Mart: 2 days" in trace and "brand" in trace.lower()  # refusal
    first = await h.pending(cid)
    asked = _asked(first)
    # Horlicks: 9 from Sri Sai, 6 to Manjunatha and 3 to New Hira. Good Day: clearance to Manjunatha.
    assert {("give", SRI_SAI, "horlicks_500", 9), ("take", MANJUNATHA, "horlicks_500", 6),
            ("take", NEW_HIRA, "horlicks_500", 3), ("take", MAHAVEER, "bournvita_500", 7)} <= asked, asked
    assert all(_item(r) != "bread_400" for r in first)

    # Manjunatha takes only 3 Horlicks; Mahaveer says no to Bournvita; everyone else says yes.
    def decide(r: Request) -> int:
        if r.shop_id == MANJUNATHA and _item(r) == "horlicks_500":
            return 3
        if r.shop_id == MAHAVEER:
            return 0
        return r.qty

    for r in first:
        await h.answer(client, login, r, decide(r))
    await h.run()
    second = await h.pending(cid)
    trace = await h.trace_text(cid)
    assert ("take", NEW_HIRA, "horlicks_500", 3) in _asked(second), _asked(second)
    assert "Sri Sai Super Mart already agreed" in trace and "not asking again" in trace
    assert not any(r.shop_id == SRI_SAI for r in second)  # the giver is not asked twice
    assert not any(r.shop_id == MAHAVEER for r in second)  # a no is remembered
    assert "Re-planning round 2" in trace

    await h.answer_all(client, login, cid, lambda r: r.qty)
    assert (await h.cycle(cid)).status == "done"
    async with sessionmaker()() as s:
        docs = (await s.exec(select(Document))).all()
    kinds = {(d.type, d.shop_id) for d in docs}
    assert ("credit_note", SRI_SAI) in kinds and ("brand_claim", SRI_SAI) in kinds
    assert any(t == "invoice" for t, _ in kinds) and any(t == "clearance_bill" for t, _ in kinds), kinds


async def test_one_shop_says_no_asks_a_receiver_that_said_yes_only_for_more(seeded, client, login):
    """The dashboard's "One shop says No" beat: Manjunatha says no to all 6 Horlicks, New Hira already said yes to 3.
    Round 2 keeps New Hira's yes (an approved move, stock on its way) and asks only about the extra units."""
    cid = await h.start(client, login)
    first = await h.pending(cid)
    for r in first:
        await h.answer(client, login, r, 0 if (r.shop_id == MANJUNATHA and _item(r) == "horlicks_500") else r.qty)
    async with sessionmaker()() as s:
        moves = (await s.exec(select(Move).where(Move.to_shop_id == NEW_HIRA, Move.item_id == "horlicks_500"))).all()
    assert [(m.status, m.approved_qty) for m in moves] == [("approved", 3)]  # round 1's yes is committed
    await h.run()
    again = [r for r in await h.pending(cid) if r.shop_id == NEW_HIRA and _item(r) == "horlicks_500"]
    assert len(again) == 1 and again[0].kind == "take", again
    more = again[0]
    assert more.message_params["already_agreed"] == 3 and more.qty >= 1  # only the extra units
    trace = await h.trace_text(cid)
    assert f"{more.qty} more × Horlicks 500 g (already agreed: 3)" in trace
    assert "New Hira Provisions already agreed to take 3 × Horlicks 500 g" in trace
    assert f"only about {more.qty} more" in trace
    assert "Sri Sai Super Mart already agreed" in trace  # the giver is not asked twice either
    assert " 1 moves" not in trace and " 1 lots" not in trace and " 1 shops" not in trace


# Columns set from the wall clock at reset time (not the pinned demo day): left out of the comparison.
VOLATILE = {"created_at", "updated_at", "stock_changed_at", "event_seq"}  # event_seq: the cursor keeps counting


async def _snapshot() -> dict[str, list[tuple]]:
    """Every demo row in every table with a distributor_id, minus wall-clock columns, in a stable order."""
    out: dict[str, list[tuple]] = {}
    async with sessionmaker()() as s:
        tables = (await s.exec(text(
            "select table_name from information_schema.columns where table_schema = 'public' "
            "and column_name = 'distributor_id' order by table_name"))).all()
        for (table,) in tables:
            cols = [c for (c,) in (await s.exec(text(
                "select column_name from information_schema.columns where table_schema = 'public' "
                f"and table_name = '{table}' order by ordinal_position"))).all() if c not in VOLATILE]
            rows = (await s.exec(text(f'select {", ".join(cols)} from "{table}" where distributor_id = :d'),
                                 params={"d": DISTRIBUTOR_ID})).all()
            out[table] = sorted((tuple(map(str, r)) for r in rows))
    return out


async def test_reset_twice_gives_identical_state(seeded, client, login):
    admin = await login(ADMIN)
    # Dirty the state first: an agent cycle with answers, so the reset has something to wipe.
    await h.start(client, login)
    for _ in range(2):
        r = await client.post("/v1/demo/reset", headers=admin, params={"today": "2026-12-12"})
        assert r.status_code == 200, r.text
    first = await _snapshot()
    r = await client.post("/v1/demo/reset", headers=admin, params={"today": "2026-12-12"})
    assert r.status_code == 200, r.text
    second = await _snapshot()
    # demo.reset events and audit lines are history: each reset adds one, by design.
    for history in ("event", "audit_event"):
        first.pop(history, None), second.pop(history, None)
    assert first.keys() == second.keys()
    for table in first:
        assert first[table] == second[table], table
    assert first["lot"] and first["sale"] and not first.get("agent_cycle")


async def test_reset_needs_its_own_switch(seeded, client, login, monkeypatch):
    from app.config import get_settings

    admin = await login(ADMIN)
    monkeypatch.setattr(get_settings(), "demo_reset_enabled", False)
    assert (await client.post("/v1/demo/reset", headers=admin)).status_code == 404


async def test_reset_refuses_a_tenant_that_is_not_synthetic_before_deleting(seeded, client, login):
    from app.models.tables import Distributor, Lot

    admin = await login(ADMIN)
    async with sessionmaker()() as s:
        d = await s.get(Distributor, DISTRIBUTOR_ID)
        d.is_synthetic = False
        s.add(d)
        await s.commit()
    try:
        r = await client.post("/v1/demo/reset", headers=admin)
        assert r.status_code == 409 and r.json()["code"] == "not_a_demo_database", r.text
        async with sessionmaker()() as s:
            assert (await s.exec(select(Lot))).first() is not None  # nothing was deleted
    finally:
        async with sessionmaker()() as s:
            d = await s.get(Distributor, DISTRIBUTOR_ID)
            d.is_synthetic = True
            s.add(d)
            await s.commit()


async def test_first_seed_refuses_a_database_with_a_real_tenant(db):
    import uuid

    from app.models.tables import Distributor
    from app.seed.load import SeedRefused, load_demo

    async with sessionmaker()() as s:
        await s.exec(text("TRUNCATE distributor CASCADE"))
        s.add(Distributor(id=uuid.uuid4(), name="A real distributor", city="Bengaluru", is_synthetic=False))
        await s.commit()
    async with sessionmaker()() as s:
        with pytest.raises(SeedRefused):
            await load_demo(s)
        await s.rollback()
