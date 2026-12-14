"""Scenario tests, one per agentic verb in playbook/CRITERIA.md A1–A6. Each asserts the trace a judge reads."""
from __future__ import annotations

import uuid
from datetime import date, timedelta

import pytest
from sqlalchemy import func
from sqlmodel import col, select

from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import (
    AgentCycle,
    Answer,
    AuditEvent,
    Document,
    Event,
    Lot,
    Move,
    Proposal,
    RoutePlan,
    Shop,
    ShopMemory,
    Stop,
)
from tests import agent_helpers as h
from tests.demo_ids import ACCOUNTANT, ADMIN, BANSAL, BANSAL_OWNER, ROUTE_ID, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db


def yes(r) -> int:
    return r.qty


async def test_a1_pursues_a_goal_over_many_steps(seeded, client, login):
    """Detect → refuse → plan → ask → answers → commit → route, as one cycle on rows."""
    cid = await h.start(client, login)
    st = await h.steps(cid)
    assert st[:2] == ["detect", "refuse"] and "plan" in st and "ask" in st
    assert (await h.cycle(cid)).status == "waiting_answers"
    await h.answer_all(client, login, cid, yes)
    c = await h.cycle(cid)
    assert c.status == "done"
    st = await h.steps(cid)
    for s in ("approve", "commit", "route", "done"):
        assert s in st, st
    text = await h.trace_text(cid)
    assert "at risk" in text and "Both owners said yes" in text and "Sent to the delivery app" in text
    async with sessionmaker()() as s:
        plan = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ROUTE_ID))).first()
        assert plan is not None
        stops = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id).order_by(Stop.seq))).all()
        assert stops[0].action == "pick_up"


async def test_a2_plans_within_budget_and_sell_through(seeded, client, login):
    cid = await h.start(client, login)
    async with sessionmaker()() as s:
        prop = (await s.exec(select(Proposal).where(Proposal.cycle_id == cid))).one()
        assert prop.solver == "cp_sat" and prop.solve_ms < 2000
        moves = (await s.exec(select(Move).where(Move.proposal_id == prop.id))).all()
        shops = {x.id: x for x in (await s.exec(select(Shop))).all()}
    spend: dict[uuid.UUID, int] = {}
    for m in moves:
        spend[m.to_shop_id] = spend.get(m.to_shop_id, 0) + m.planned_qty * m.unit_price_paise
        assert m.item_id != "bread_400"  # refused, never moved
    for sid, paise in spend.items():
        assert paise <= shops[sid].weekly_budget_paise - shops[sid].spent_this_week_paise
    assert "OR-Tools CP-SAT" in await h.trace_text(cid)


async def test_a3_acts_on_the_right_phones_and_systems(seeded, client, login, open_all_day):
    """Requests reach only the asked shop; receivers never see the giver's sales; route + drafts are made."""
    cid = await h.start(client, login)
    async with sessionmaker()() as s:
        evs = (await s.exec(select(Event).where(Event.type == "request.created"))).all()
    assert evs
    for e in evs:
        assert [a for a in e.audiences if a.startswith("shop:")] == [f"shop:{e.payload['shop_id']}"]
        if e.payload["kind"] == "take":
            # The givers' names (keys sharma, gill, verma) and rates never reach a receiver.
            assert not any(g in str(e.payload) for g in ("Sri Sai", "Sri Lakshmi", "Basava")), e.payload
    # Bansal's inbox shows only Bansal's requests.
    bh = await login(BANSAL_OWNER)
    inbox = (await client.get(f"/v1/shops/{BANSAL}/requests", headers=bh)).json()["items"]
    assert inbox and all(r["shop_id"] == str(BANSAL) for r in inbox)
    assert (await client.get(f"/v1/shops/{SHARMA}/requests", headers=bh)).status_code == 404
    # A slow shop gets a reminder, then the WhatsApp fallback, flagged as the simulated channel (the day book says
    # once, above the feed, that WhatsApp is simulated: ADR-042).
    now = utcnow()
    await h.run(now + timedelta(hours=5))
    await h.run(now + timedelta(hours=9))
    text = await h.trace_text(cid)
    assert "Sent a reminder in the app" in text and "Sent the question on WhatsApp" in text
    fallbacks = [t for t in (await h.cycle(cid)).trace if t["step"] == "fallback"]
    assert fallbacks and all(t["data"]["simulated_channel"] == "whatsapp" for t in fallbacks)
    async with sessionmaker()() as s:
        n = (await s.exec(select(func.count()).select_from(AuditEvent).where(
            AuditEvent.action == "message.whatsapp_simulated"))).one()
    reminded_once = text.count("Sent a reminder")
    await h.run(now + timedelta(hours=9, minutes=5))  # a second sweep sends nothing twice
    assert (await h.trace_text(cid)).count("Sent a reminder") == reminded_once
    assert n == len(await h.pending(cid))


async def test_a4_remembers_declines_and_caps_across_cycles(seeded, client, login):
    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    take = next(r for r in reqs if r.kind == "take")
    item = take.message_params["item_id"]
    # Every receiver says no to this item, so it is still at risk in the next cycle.
    await h.answer_all(client, login, cid,
                       lambda r: 0 if r.kind == "take" and r.message_params["item_id"] == item else r.qty)
    assert "Remembered: won't offer it to them for 14 days" in await h.trace_text(cid)
    async with sessionmaker()() as s:
        mem = (await s.exec(select(ShopMemory).where(ShopMemory.shop_id == take.shop_id,
                                                     ShopMemory.kind == "decline"))).one()
        assert mem.item_id == item and mem.expires_at > utcnow() + timedelta(days=13)
    # The next cycle says what it remembered and does not ask that shop for that item again.
    cid2 = await h.start(client, login)
    text = await h.trace_text(cid2)
    assert "Remembered:" in text and "said no to" in text
    for r in await h.requests_of(cid2):
        assert not (r.kind == "take" and r.shop_id == take.shop_id and r.message_params["item_id"] == item)
    # The shop's own owner can see and forget it.
    oh = await login(await h.owner_phone_of(take.shop_id))
    items = (await client.get(f"/v1/shops/{take.shop_id}/memory", headers=oh)).json()["items"]
    row = next(m for m in items if m["kind"] == "decline")
    assert (await client.delete(f"/v1/shop-memory/{row['id']}", headers=oh)).status_code == 204
    other = await login(SHARMA_OWNER if take.shop_id != SHARMA else BANSAL_OWNER)
    assert (await client.get(f"/v1/shops/{take.shop_id}/memory", headers=other)).status_code == 404


async def test_a5_recovers_from_partial_expiry_and_restart(seeded, client, login):
    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    take = next(r for r in reqs if r.kind == "take" and r.qty > 1)
    gives_before = [r for r in reqs if r.kind == "give" and r.lot_id == take.lot_id]
    await h.answer_all(client, login, cid, lambda r: r.qty // 2 if r.id == take.id else r.qty)
    allr = await h.requests_of(cid)
    later = [r for r in allr if r.kind == "give" and r.lot_id == take.lot_id and r.id not in {g.id for g in gives_before}]
    assert all(r.status == "accepted" for r in later)  # the holder was not asked again
    text = await h.trace_text(cid)
    assert "accepted only" in text and "Re-planning round 2" in text
    if later:
        assert "already agreed to give" in text
    # Every approval, including round 2's that reused the holder's earlier yes, names both owners.
    async with sessionmaker()() as s:
        approvals = (await s.exec(select(AuditEvent).where(AuditEvent.action == "move.approved"))).all()
    assert approvals and all(len(a.detail["approved_by"]) == 2 for a in approvals)


async def test_a5_unanswered_requests_expire_and_replan(seeded, client, login):
    cid = await h.start(client, login)
    first = await h.pending(cid)
    far = max(r.expires_at for r in first) + timedelta(minutes=1)
    await h.run(far)
    text = await h.trace_text(cid)
    assert "Treating it as a no" in text
    assert all(r.status != "pending" or r.created_at >= far - timedelta(minutes=2) for r in await h.requests_of(cid))


async def test_a5_resumes_after_a_restart(seeded, client, login):
    """A worker died mid-step: the cycle is `running` with a lease in the past. The next worker finishes it."""
    admin = await login(ADMIN)
    r = await client.post(f"/v1/routes/{ROUTE_ID}/agent-cycles", headers=admin)
    cid = uuid.UUID(r.json()["id"])
    async with sessionmaker()() as s:
        c = await s.get(AgentCycle, cid)
        c.status, c.lease_until = "running", utcnow() - timedelta(seconds=5)
        s.add(c)
        await s.commit()
    await h.run()
    assert (await h.cycle(cid)).status == "waiting_answers"
    assert (await h.steps(cid))[0] == "detect"


async def test_a5_failed_stop_asks_owners_for_next_van_day_or_cancels(seeded, client, login):
    """A failed stop is recorded at once; its moves wait for both owners' yes before the new van day (task c3)."""
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, yes)
    async with sessionmaker()() as s:
        plan = (await s.exec(select(RoutePlan).order_by(col(RoutePlan.version).desc()))).first()
        stop = (await s.exec(select(Stop).where(Stop.route_plan_id == plan.id, Stop.action == "pick_up"))).first()
    from tests.demo_ids import DRIVER
    dh = await login(DRIVER)
    r = await client.post(f"/v1/stops/{stop.id}/fail", headers=dh, json={"reason": "shop_closed"})
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["pending_move_ids"] or body["cancelled_move_ids"]
    assert body["rescheduled_move_ids"] == []  # nothing moves before both owners say yes
    text = "\n".join(t["msg"] for t in (await h.cycle(cid)).trace)
    assert "couldn't finish the stop" in text
    assert "asked them" in text or not body["pending_move_ids"]
    async with sessionmaker()() as s:
        for mid in body["pending_move_ids"]:
            m = await s.get(Move, uuid.UUID(mid))
            assert m.run_on == plan.run_on and m.pending_run_on == date_of(body["next_visit_on"])
            assert m.status == "approved"
        for mid in body["cancelled_move_ids"]:
            assert (await s.get(Move, uuid.UUID(mid))).status == "cancelled"
        new_plan = (await s.exec(select(RoutePlan).where(RoutePlan.run_on == date_of(body["next_visit_on"]))
                                 .order_by(col(RoutePlan.version).desc()))).first()
        assert new_plan is None  # the new day's route waits for the owners
    assert (await client.post(f"/v1/stops/{stop.id}/fail", headers=dh, json={"reason": "shop_closed"})).status_code == 409
    # The dashboard's delivery view lists the exception: which shop, which van day.
    from tests.demo_ids import ACCOUNTANT
    rows = (await client.get("/v1/audit-events", params={"action": "stop.failed"}, headers=await login(ACCOUNTANT))).json()
    d = rows["items"][0]["detail"]
    assert d["shop_id"] == str(stop.shop_id) and d["run_on"] == plan.run_on.isoformat() and d["reason"] == "shop_closed"


def date_of(s: str):
    from datetime import date
    return date.fromisoformat(s)


async def test_a6_nothing_commits_without_both_yeses(seeded, client, login):
    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    give = next(r for r in reqs if r.kind == "give")
    takes = [r for r in reqs if r.kind == "take" and r.lot_id == give.lot_id]
    for t in takes:
        await h.answer(client, login, t, t.qty)  # every receiver says yes
    async with sessionmaker()() as s:
        lot = await s.get(Lot, give.lot_id)
        assert lot.reserved_qty == 0  # the holder hasn't answered: nothing reserved, nothing drafted
        assert (await s.exec(select(func.count()).select_from(Move).where(
            Move.lot_id == give.lot_id, Move.status == "approved"))).one() == 0
    # A helper or another owner can't answer for the holder.
    other = await login(BANSAL_OWNER if give.shop_id != BANSAL else SHARMA_OWNER)
    assert (await client.post(f"/v1/requests/{give.id}/answer", headers=other, json={"accepted_qty": 1})).status_code == 404
    await h.answer(client, login, give, give.qty)
    async with sessionmaker()() as s:
        moves = (await s.exec(select(Move).where(Move.lot_id == give.lot_id, Move.status == "approved"))).all()
        lot = (await s.exec(select(Lot).where(Lot.id == give.lot_id).execution_options(populate_existing=True))).one()
        assert moves and lot.reserved_qty == sum(m.approved_qty for m in moves)
        docs = (await s.exec(select(Document).where(col(Document.move_id).in_([m.id for m in moves])))).all()
        assert docs and all(d.status == "draft" for d in docs)
        approvals = (await s.exec(select(AuditEvent).where(AuditEvent.action == "move.approved"))).all()
        assert approvals and all(len(a.detail["approved_by"]) >= 2 for a in approvals)
    # The holder can't answer twice; the accountant can't run the agent.
    oh = await login(await h.owner_phone_of(give.shop_id))
    r = await client.post(f"/v1/requests/{give.id}/answer", headers=oh, json={"accepted_qty": 0})
    assert r.status_code == 409 and r.json()["code"] == "request_closed"
    acc = await login(ACCOUNTANT)
    assert (await client.post(f"/v1/routes/{ROUTE_ID}/agent-cycles", headers=acc)).status_code == 403
    detail = (await client.get(f"/v1/agent-cycles/{cid}", headers=acc)).json()
    assert detail["trace"] == [] and detail["moves"]
    assert all(r["message_params"] == {} for r in detail["requests"])  # they quote selling rates
    assert (await client.get(f"/v1/shops/{BANSAL}/requests", headers=acc)).status_code == 404
    assert (await client.get(f"/v1/agent-cycles/{cid}", headers=oh)).status_code == 404


async def test_one_cycle_at_a_time(seeded, client, login):
    admin = await login(ADMIN)
    assert (await client.post(f"/v1/routes/{ROUTE_ID}/agent-cycles", headers=admin)).status_code == 202
    r = await client.post(f"/v1/routes/{ROUTE_ID}/agent-cycles", headers=admin)
    assert r.status_code == 409 and r.json()["code"] == "cycle_in_progress"


async def test_offers_stay_open_when_the_clock_is_past_the_pinned_van_day(db, client, login):
    """The demo route's day is pinned. Once the real clock passes its next van day, an offer used to be born expired,
    so no owner could answer and the cycle ended with nothing moved (task 32)."""
    from app.seed.load import load_demo

    async with sessionmaker()() as s:
        await load_demo(s, date(2026, 1, 3))  # the van day after it is long gone
        await s.commit()
    cid = await h.start(client, login)
    asked = await h.pending(cid)
    assert asked and all(r.expires_at > utcnow() + timedelta(hours=11) for r in asked)
    await h.run()  # the sweep closes none of them
    assert {r.id for r in await h.pending(cid)} == {r.id for r in asked}
    await h.answer(client, login, asked[0], asked[0].qty)


async def test_approved_stock_is_not_at_risk_again(seeded, client, login):
    """After every offer is approved only the refused bread stays at risk, and a second run asks nobody (task 32)."""
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)
    admin = await login(ADMIN)
    lots = (await client.get(f"/v1/routes/{ROUTE_ID}/twin", headers=admin)).json()["lots"]
    assert {lt["item_id"] for lt in lots if lt["risk"]} == {"bread_400"}
    again = await h.start(client, login)
    assert await h.pending(again) == []


async def test_a_holders_yes_is_spent_once_across_replans(seeded, client, login):
    """Codex review 4 of #92 (the in-memory agent counted a carried yes twice). In the service a carried give has
    no answer row, so it never adds to the holder's yes; per lot, approved units never exceed what the holder said."""
    cid = await h.start(client, login)
    first_take: dict = {}

    def decide(r) -> int:
        if r.kind == "give":
            return r.qty
        if first_take.setdefault(r.lot_id, r.id) == r.id:
            return 1  # the first receiver takes only 1, so the agent re-plans around the rest
        return 0

    await h.answer_all(client, login, cid, decide)
    allr = await h.requests_of(cid)
    async with sessionmaker()() as s:
        answers = {a.request_id: a.accepted_qty for a in (await s.exec(select(Answer).where(
            col(Answer.request_id).in_([r.id for r in allr])))).all()}
        moves = (await s.exec(select(Move).join(Proposal, Proposal.id == Move.proposal_id)
                              .where(Proposal.cycle_id == cid))).all()
    gives = [r for r in allr if r.kind == "give"]
    carried = [r for r in gives if r.status == "accepted" and r.id not in answers]
    assert carried, "a re-plan should reuse an earlier yes at least once"
    assert (await h.cycle(cid)).status == "done"
    for lot in {r.lot_id for r in gives}:
        said = sum(answers.get(r.id, 0) for r in gives if r.lot_id == lot)
        approved = sum(m.approved_qty for m in moves if m.lot_id == lot)
        assert approved <= said, (lot, approved, said)
