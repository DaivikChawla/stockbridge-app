"""Helpers for the agent scenario tests: run the worker, answer as each owner, read the trace."""
from __future__ import annotations

import uuid
from collections.abc import Callable
from datetime import datetime

from sqlmodel import col, select

from app.agent import worker
from app.db import sessionmaker
from app.models.tables import AgentCycle, AppUser, Proposal, Request, UserScope
from tests.demo_ids import ADMIN, ROUTE_ID


async def run(now: datetime | None = None) -> int:
    from app.main import app
    return await worker.run_once(app.state, now)


async def start(client, login) -> uuid.UUID:
    admin = await login(ADMIN)
    r = await client.post(f"/v1/routes/{ROUTE_ID}/agent-cycles", headers=admin)
    assert r.status_code == 202, r.text
    await run()
    return uuid.UUID(r.json()["id"])


async def cycle(cid: uuid.UUID) -> AgentCycle:
    async with sessionmaker()() as s:
        c = await s.get(AgentCycle, cid)
        assert c is not None
        return c


async def steps(cid: uuid.UUID) -> list[str]:
    return [t["step"] for t in (await cycle(cid)).trace]


async def trace_text(cid: uuid.UUID) -> str:
    return "\n".join(t["msg"] for t in (await cycle(cid)).trace)


async def pending(cid: uuid.UUID | None = None) -> list[Request]:
    async with sessionmaker()() as s:
        q = select(Request).join(Proposal, Proposal.id == Request.proposal_id).where(Request.status == "pending")
        if cid:
            q = q.where(Proposal.cycle_id == cid)
        return list((await s.exec(q.order_by(Request.id))).all())


async def owner_phone_of(shop_id: uuid.UUID) -> str:
    async with sessionmaker()() as s:
        return (await s.exec(select(AppUser.phone).join(UserScope, UserScope.user_id == AppUser.id).where(
            UserScope.shop_id == shop_id, AppUser.role == "shop_owner"))).one()


async def answer(client, login, req: Request, qty: int, **extra) -> dict:
    h = await login(await owner_phone_of(req.shop_id))
    r = await client.post(f"/v1/requests/{req.id}/answer", headers=h, json={"accepted_qty": qty, **extra})
    assert r.status_code == 200, r.text
    return r.json()


async def answer_all(client, login, cid: uuid.UUID, decide: Callable[[Request], int], limit: int = 60) -> None:
    """Answer every pending request (re-plans included) until the cycle has nothing left to ask."""
    for _ in range(limit):
        reqs = await pending(cid)
        if not reqs:
            await run()
            if not await pending(cid):
                return
            continue
        for req in reqs:
            await answer(client, login, req, decide(req))
        await run()
    raise AssertionError("cycle did not settle")


async def requests_of(cid: uuid.UUID) -> list[Request]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(Request).join(Proposal, Proposal.id == Request.proposal_id)
                                  .where(Proposal.cycle_id == cid).order_by(col(Request.created_at), Request.id))).all())
