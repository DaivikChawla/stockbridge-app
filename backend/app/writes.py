"""The single write path for anything that touches stock on a route (ARCHITECTURE §3).

`route_write` holds the route's asyncio lock, locks the route row, runs the change, appends outbox events
with the next `route.event_seq` numbers, stores the idempotent response, and commits, all in one
transaction. After the commit it hands the events to `app.state.publish` (a no-op until prompt 13 adds
the WebSocket hub).
"""
from __future__ import annotations

import asyncio
import hashlib
import uuid
from collections.abc import Awaitable, Callable
from dataclasses import dataclass, field
from typing import Any, TypeVar

from fastapi import Request
from fastapi.encoders import jsonable_encoder
from fastapi.responses import JSONResponse
from sqlalchemy.exc import IntegrityError
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.authz import Principal
from app.errors import ApiError
from app.models.tables import AuditEvent, Event, IdempotencyRecord, Route

T = TypeVar("T")


@dataclass
class EventDraft:
    type: str
    entity: str
    entity_id: str
    audiences: list[str]
    payload: dict[str, Any] = field(default_factory=dict)
    entity_version: int | None = None


Mutation = Callable[[Route], Awaitable[tuple[T, list[EventDraft]]]]


@dataclass
class Idem:
    """An Idempotency-Key in flight: who, which concrete endpoint, which key, which body."""

    endpoint: str
    key: uuid.UUID
    body_hash: str


def route_locks(request: Request) -> dict[uuid.UUID, asyncio.Lock]:
    return request.app.state.route_locks


async def no_publish(_: list[Event]) -> None:
    """Prompt 13 replaces this with the WebSocket hub. It is called under the route lock after the commit, so it
    must only enqueue (in seq order) and never wait on sockets."""


def body_hash(*parts: bytes | str) -> str:
    h = hashlib.sha256()
    for part in parts:
        h.update(part.encode() if isinstance(part, str) else part)
        h.update(b"\x00")
    return h.hexdigest()


async def _stored(p: Principal, idem: Idem) -> JSONResponse | None:
    rec = (await p.session.exec(select(IdempotencyRecord).where(
        IdempotencyRecord.actor_user_id == p.id, IdempotencyRecord.endpoint == idem.endpoint,
        IdempotencyRecord.key == idem.key))).first()
    if rec is None:
        return None
    if rec.body_hash != idem.body_hash:
        raise ApiError(422, "idempotency_mismatch", "This key was used with a different request")
    if rec.status != "completed" or rec.response_status is None:
        raise ApiError(409, "idempotency_in_progress", "The first request with this key is still running")
    return JSONResponse(rec.response_body, status_code=rec.response_status, headers={"Idempotent-Replayed": "true"})


async def idempotent_replay(p: Principal, request: Request, key: uuid.UUID | None,
                            digest: str) -> tuple[Idem | None, JSONResponse | None]:
    """Same key and body → the stored response. Same key, other body → 422. Still running → 409.

    This early check saves work; the authoritative check runs again inside `route_write` after the route row is
    locked, so two concurrent retries (even on two API instances) can't both run the change."""
    if key is None:
        return None, None
    idem = Idem(endpoint=f"{request.method} {request.url.path}", key=key, body_hash=digest)
    return idem, await _stored(p, idem)


async def route_write(request: Request, p: Principal, route_id: uuid.UUID, mutate: Mutation[T],
                      idem: Idem | None = None, status_code: int = 200) -> T | JSONResponse:
    session: AsyncSession = p.session
    lock = route_locks(request).setdefault(route_id, asyncio.Lock())
    # End the read-only transaction from auth and checks, so a request queued on the lock holds no pooled
    # connection (the free tier has few). Loaded objects stay usable (expire_on_commit=False).
    if session.in_transaction():
        await session.commit()
    async with lock:
        try:
            route = (await session.exec(select(Route).where(Route.id == route_id).with_for_update()
                                        .execution_options(populate_existing=True))).one()
            if idem is not None and (replay := await _stored(p, idem)) is not None:
                await session.rollback()
                return replay  # a retry that waited on the route lock while the first request finished
            result, drafts = await mutate(route)
            events = append_events(session, p, route, drafts)
            if idem is not None:
                session.add(IdempotencyRecord(
                    distributor_id=p.distributor_id, actor_user_id=p.id, endpoint=idem.endpoint, key=idem.key,
                    body_hash=idem.body_hash, status="completed", response_status=status_code,
                    response_body=jsonable_encoder(result)))
            await session.commit()
            # Still under the route lock, so routes publish in seq order. Prompt 13's publisher must only
            # enqueue (no socket I/O here).
            await request.app.state.publish(events)
        except IntegrityError as exc:
            await session.rollback()
            raise ApiError(409, "conflict", "This change clashes with another one",
                           str(exc.orig).split("\n")[0]) from None
        except BaseException:
            await session.rollback()
            raise
    return result


def append_events(session: AsyncSession, p: Principal | None, route: Route, drafts: list[EventDraft]) -> list[Event]:
    events = []
    for d in drafts:
        route.event_seq += 1
        ev = Event(distributor_id=route.distributor_id, route_id=route.id, seq=route.event_seq, type=d.type,
                   entity=d.entity, entity_id=d.entity_id, entity_version=d.entity_version, audiences=d.audiences,
                   payload=jsonable_encoder(d.payload), actor_user_id=p.id if p else None)
        session.add(ev)
        events.append(ev)
    session.add(route)
    return events


def audit(session: AsyncSession, distributor_id: uuid.UUID, actor: uuid.UUID | None, action: str, entity: str,
          entity_id: Any, detail: dict[str, Any] | None = None) -> None:
    session.add(AuditEvent(distributor_id=distributor_id, actor_user_id=actor, action=action, entity=entity,
                           entity_id=str(entity_id), detail=jsonable_encoder(detail or {})))
