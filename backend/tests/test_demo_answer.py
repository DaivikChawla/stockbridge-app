"""The dashboard's "Answer for owners" panel (prompt 28): a **Simulated** answer, demo mode only.

It must never read as the owner's consent: the answer and the audit name the admin, the trace says it was a demo
answer from the dashboard (and flags it `simulated`; ADR-042), and no answer habit is learnt from it.
"""
from __future__ import annotations

import uuid

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import Answer, AuditEvent, ShopMemory
from tests import agent_helpers as h
from tests.demo_ids import ADMIN, SHARMA_OWNER

pytestmark = pytest.mark.db


async def _admin_id() -> uuid.UUID:
    from app.models.tables import AppUser

    async with sessionmaker()() as s:
        return (await s.exec(select(AppUser.id).where(AppUser.phone == ADMIN))).one()


async def test_simulated_answer_is_the_admins_not_the_owners(seeded, client, login):
    cid = await h.start(client, login)
    req = (await h.pending(cid))[0]
    admin = await login(ADMIN)
    r = await client.post(f"/v1/demo/requests/{req.id}/answer", headers=admin, json={"accepted_qty": req.qty})
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "accepted"
    assert r.json()["accepted_qty"] == req.qty and r.json()["answered_at"]  # the answer rides on the request
    detail = (await client.get(f"/v1/agent-cycles/{cid}", headers=admin)).json()
    row = next(x for x in detail["requests"] if x["id"] == str(req.id))
    assert row["accepted_qty"] == req.qty
    assert all(x["accepted_qty"] is None for x in detail["requests"] if x["status"] == "pending")

    admin_id = await _admin_id()
    async with sessionmaker()() as s:
        ans = (await s.exec(select(Answer).where(Answer.request_id == req.id))).one()
        assert ans.user_id == admin_id  # never recorded as the owner's tap
        audits = (await s.exec(select(AuditEvent).where(AuditEvent.entity_id == req.id))).all()
        by_action = {a.action: a for a in audits}
        assert by_action["demo.answer_simulated"].actor_user_id == admin_id
        assert by_action["request.accepted"].detail["simulated"] is True
        habits = (await s.exec(select(ShopMemory).where(ShopMemory.shop_id == req.shop_id,
                                                        ShopMemory.kind == "answer_time"))).all()
        assert habits == []  # no "usually answers in 0 min" learnt from a simulation

    line = next(t for t in (await h.cycle(cid)).trace if t["data"].get("request_id") == str(req.id)
                and t["step"] == "approve")
    assert "(Demo answer from the dashboard.)" in line["msg"] and line["data"]["simulated"] is True

    again = await client.post(f"/v1/demo/requests/{req.id}/answer", headers=admin, json={"accepted_qty": 0})
    assert again.status_code == 409


async def test_simulated_answer_only_for_the_demo_admin_in_demo_mode(seeded, client, login, monkeypatch):
    from app.config import get_settings

    cid = await h.start(client, login)
    req = (await h.pending(cid))[0]
    url = f"/v1/demo/requests/{req.id}/answer"
    owner = await login(SHARMA_OWNER)
    assert (await client.post(url, headers=owner, json={"accepted_qty": 1})).status_code == 403
    admin = await login(ADMIN)
    too_many = await client.post(url, headers=admin, json={"accepted_qty": req.qty + 1})
    assert too_many.status_code == 422
    monkeypatch.setattr(get_settings(), "demo_mode", False)
    assert (await client.post(url, headers=admin, json={"accepted_qty": 1})).status_code == 404


async def test_commits_after_simulated_answers_say_so(seeded, client, login):
    """A move approved on a simulated answer never reads "Both owners said yes" (AGENTS.md §5)."""
    cid = await h.start(client, login)
    admin = await login(ADMIN)
    while reqs := await h.pending(cid):
        for r in reqs:
            res = await client.post(f"/v1/demo/requests/{r.id}/answer", headers=admin, json={"accepted_qty": r.qty})
            assert res.status_code == 200, res.text
        await h.run()
    trace = (await h.cycle(cid)).trace
    commits = [t for t in trace if t["step"] == "commit"]
    assert commits and all("(demo answers from the dashboard)" in t["msg"] and "Both owners said yes" not in t["msg"]
                           for t in commits)
    assert all(t["data"]["simulated"] is True for t in commits)
    assert "demo panel" in trace[-1]["msg"] and trace[-1]["step"] == "done" and trace[-1]["data"]["simulated"] is True
    assert "All owners answered" not in trace[-1]["msg"]
    detail = (await client.get(f"/v1/agent-cycles/{cid}", headers=admin)).json()
    assert all(r["simulated"] for r in detail["requests"] if r["accepted_qty"] is not None)
    async with sessionmaker()() as s:
        moves = (await s.exec(select(AuditEvent).where(AuditEvent.action == "move.approved"))).all()
        assert moves and all(a.detail["simulated"] is True for a in moves)


async def test_simulated_no_is_not_remembered_and_never_reads_as_the_owners(seeded, client, login):
    """A simulated no shapes only this cycle: no decline memory for later runs, and the owner's message says so."""
    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    admin = await login(ADMIN)
    res = await client.post(f"/v1/demo/requests/{take.id}/answer", headers=admin, json={"accepted_qty": 0})
    assert res.status_code == 200 and res.json()["status"] == "declined" and res.json()["simulated"] is True
    async with sessionmaker()() as s:
        kept = (await s.exec(select(ShopMemory).where(ShopMemory.shop_id == take.shop_id,
                                                      ShopMemory.kind.in_(("decline", "cap"))))).all()
        assert kept == []
    line = next(t for t in (await h.cycle(cid)).trace if t["data"].get("request_id") == str(take.id)
                and t["step"] == "decline")
    assert "Not remembered" in line["msg"] and "Remembered:" not in line["msg"]
    msg = (await client.get(f"/v1/requests/{take.id}/message", headers=admin, params={"locale": "en"})).json()
    assert msg["text"].startswith("Simulated:") and "You did not answer" in msg["text"]
