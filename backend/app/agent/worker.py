"""The agent worker: a loop in the API process that claims agent_cycle rows and runs them (ARCHITECTURE §4).

Durable by design: the cycle row is the job. A claim sets `status=running` and a lease; a step is one
transaction. If the process dies mid-step, the transaction rolls back and the lease runs out, so the next
worker (after a restart) claims the cycle again and repeats the step from the rows. The CP-SAT solve runs
outside the route lock; the write re-checks that nothing on the route changed (`route.event_seq`) and solves
again under the lock if it did.
"""
from __future__ import annotations

import asyncio
import contextlib
import logging
import uuid
from collections.abc import Awaitable, Callable
from datetime import datetime, timedelta
from typing import Any, TypeVar

from sqlmodel import col, select

from app.agent import service
from app.agent.service import Ctx
from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import AgentCycle, Move, Proposal, Request, Route
from app.writes import append_events

log = logging.getLogger("stockbridge.agent")
LEASE = timedelta(seconds=60)
POLL_S = 2.0
T = TypeVar("T")


async def system_write(state: Any, route_id: uuid.UUID, now: datetime, mutate: Callable[[Ctx], Awaitable[T]],
                       actor: uuid.UUID | None = None) -> T:
    """`route_write` for the agent itself: the route's asyncio lock, its row lock, outbox events, one commit."""
    lock = state.route_locks.setdefault(route_id, asyncio.Lock())
    async with lock, sessionmaker()() as s:
        try:
            route = (await s.exec(select(Route).where(Route.id == route_id).with_for_update()
                                  .execution_options(populate_existing=True))).one()
            ctx = Ctx(session=s, route=route, now=now, actor=actor)
            result = await mutate(ctx)
            events = append_events(s, None, route, ctx.drafts)
            await s.commit()
            await state.publish(events)
        except BaseException:
            await s.rollback()
            raise
    return result


async def claim(route_id: uuid.UUID | None = None) -> list[tuple[uuid.UUID, uuid.UUID]]:
    """Claim runnable cycles: pending ones, and running ones whose lease ran out (a crashed worker). Leases use
    the real clock, so a simulated `now` in demo mode never strands a claim in the future."""
    real = utcnow()
    async with sessionmaker()() as s:
        q = select(AgentCycle).where(
            (AgentCycle.status == "pending")
            | ((AgentCycle.status == "running") & (col(AgentCycle.lease_until).is_(None)
                                                    | (col(AgentCycle.lease_until) < real))))
        if route_id is not None:
            q = q.where(AgentCycle.route_id == route_id)
        rows = list((await s.exec(q
            .order_by(AgentCycle.created_at).with_for_update(skip_locked=True).limit(10))).all())
        for c in rows:
            c.status, c.lease_until = "running", real + LEASE
            if c.started_at is None:
                c.started_at = real
            s.add(c)
        out = [(c.id, c.route_id) for c in rows]
        await s.commit()
    return out


async def run_cycle_step(state: Any, cycle_id: uuid.UUID, route_id: uuid.UUID, now: datetime) -> None:
    pre: Any = None
    seq0 = -1
    try:
        # Solve outside the lock on a snapshot, and off the event loop (CP-SAT releases the GIL).
        async with sessionmaker()() as s:
            route = await s.get(Route, route_id)
            cycle = await s.get(AgentCycle, cycle_id)
            assert route is not None and cycle is not None
            seq0 = route.event_seq
            pi = await service.plan_input(s, route, cycle, now)
            pre = (pi, *await asyncio.to_thread(service.solve, pi))
    except Exception:  # plan again under the lock; if that fails too, the cycle is marked failed below
        log.exception("agent cycle %s: snapshot plan failed", cycle_id)

    async def write(ctx: Ctx) -> None:
        cycle = (await ctx.session.exec(select(AgentCycle).where(AgentCycle.id == cycle_id).with_for_update()
                                        .execution_options(populate_existing=True))).one()
        if cycle.status != "running":
            return  # someone else finished it
        unchanged = pre is not None and ctx.route.event_seq == seq0
        await service.run_round(ctx, cycle, pre if unchanged else None)

    try:
        await system_write(state, route_id, now, write)
    except Exception as exc:  # a bug, not a crash: mark the cycle failed and say why in the trace
        log.exception("agent cycle %s failed", cycle_id)
        err = type(exc).__name__

        async def failed(ctx: Ctx) -> None:
            cycle = (await ctx.session.exec(select(AgentCycle).where(AgentCycle.id == cycle_id)
                                            .with_for_update())).one()
            ctx.step(cycle, "done", f"The agent stopped with an error ({err}). Nothing was "
                                    "committed in this step; run it again.", None)
            cycle.status, cycle.finished_at, cycle.lease_until = "failed", ctx.now, None
        await system_write(state, route_id, now, failed)


async def routes_to_sweep(now: datetime) -> list[uuid.UUID]:
    """Routes with a question open, or with an approved move whose van day passed without a pick-up."""
    async with sessionmaker()() as s:
        asking = set((await s.exec(select(AgentCycle.route_id).join(Proposal, Proposal.cycle_id == AgentCycle.id)
                                  .join(Request, Request.proposal_id == Proposal.id)
                                  .where(Request.status == "pending").distinct())).all())
        left = set((await s.exec(select(AgentCycle.route_id).join(Proposal, Proposal.cycle_id == AgentCycle.id)
                                 .join(Move, Move.proposal_id == Proposal.id)
                                 .join(Route, Route.id == AgentCycle.route_id)
                                 .where(*service.never_left(now)).distinct())).all())
        return sorted(asking | left)


async def run_once(state: Any, now: datetime | None = None, route_id: uuid.UUID | None = None) -> int:
    """One pass: sweep reminders, expiries and moves that never left, then run every claimable cycle. Returns steps done."""
    now = now or utcnow()
    done = 0
    for rid in await routes_to_sweep(now):
        if route_id is None or rid == route_id:
            try:  # one bad route never blocks the others, or the planning below
                done += await system_write(state, rid, now, service.sweep)
            except Exception:
                log.exception("agent sweep failed on route %s", rid)
    for _ in range(service.MAX_ROUNDS + 2):  # a re-plan can queue the next round straight away
        claimed = await claim(route_id)
        if not claimed:
            break
        for cid, rid in claimed:
            await run_cycle_step(state, cid, rid, now)
            done += 1
    return done


def wake(state: Any) -> None:
    ev = getattr(state, "agent_wake", None)
    if ev is not None:
        ev.set()


async def run(state: Any) -> None:
    """The loop started in the app's lifespan."""
    state.agent_wake = asyncio.Event()
    while True:
        with contextlib.suppress(TimeoutError):
            await asyncio.wait_for(state.agent_wake.wait(), POLL_S)
        state.agent_wake.clear()
        try:
            await run_once(state)
        except Exception:  # keep the loop alive; the next pass retries
            log.exception("agent worker pass failed")
