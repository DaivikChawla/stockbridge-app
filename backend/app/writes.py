"""The single write path for anything that touches stock on a route (ARCHITECTURE §3).

`route_write` holds the route's asyncio lock, locks the route row, runs the change, appends outbox events
with the next `route.event_seq` numbers, stores the idempotent response, and commits, all in one
transaction. After the commit it hands the events to `app.state.publish` (the broker in app/realtime/hub.py).

**Every event goes through here** (or the demo reset, which takes every route lock): seq numbers are only
allocated under the route lock and the route row lock. Writes that emit no event and touch no route use
`commit_idempotent`.

Idempotency (ARCHITECTURE §7, ADR-015): every write endpoint takes an optional `Idempotency-Key`. Same key and
body → the stored response (header `Idempotent-Replayed: true`); same key, other body → 422; still running
→ 409. The record is written in the same transaction as the change, so a change and its record commit together.
"""
from __future__ import annotations

import asyncio
import hashlib
import uuid
from collections.abc import Awaitable, Callable
from dataclasses import dataclass, field
from typing import Annotated, Any, TypeVar

from fastapi import Header, Request, Response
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


IdempotencyKey = Annotated[uuid.UUID | None, Header(
    alias="Idempotency-Key",
    description="UUID made when the write is created on the device. A retry with the same key and body gets the "
                "first response back; the change happens once. Kept 7 days.")]

Mutation = Callable[[Route], Awaitable[tuple[T, list[EventDraft]]]]


@dataclass
class Idem:
    """An Idempotency-Key in flight: who, which concrete endpoint, which key, which body."""

    endpoint: str
    key: uuid.UUID
    body_hash: str
    # Plain ids, captured up front: after a rollback the ORM user is expired and can't be read in async code.
    actor_id: uuid.UUID
    distributor_id: uuid.UUID


def route_locks(request: Request) -> dict[uuid.UUID, asyncio.Lock]:
    return request.app.state.route_locks


async def no_publish(_: list[Event]) -> None:
    """For tests and scripts without live streams. The real publisher (`LocalBroker.publish`) is called under the
    route lock after the commit, so it only enqueues (in seq order) and never waits on sockets."""


class IdempotentReplay(Exception):
    """Raised with the stored response of an earlier request with the same key (handled in app/errors.py)."""

    def __init__(self, response: Response) -> None:
        self.response = response


def body_hash(*parts: bytes | str) -> str:
    h = hashlib.sha256()
    for part in parts:
        h.update(part.encode() if isinstance(part, str) else part)
        h.update(b"\x00")
    return h.hexdigest()


async def stored_response(p: Principal, idem: Idem) -> Response | None:
    rec = (await p.session.exec(select(IdempotencyRecord).where(
        IdempotencyRecord.actor_user_id == idem.actor_id, IdempotencyRecord.endpoint == idem.endpoint,
        IdempotencyRecord.key == idem.key))).first()
    if rec is None:
        return None
    if rec.body_hash != idem.body_hash:
        raise ApiError(422, "idempotency_mismatch", "This key was used with a different request")
    if rec.status != "completed" or rec.response_status is None:
        raise ApiError(409, "idempotency_in_progress", "The first request with this key is still running")
    headers = {"Idempotent-Replayed": "true"}
    if rec.response_status == 204:
        return Response(status_code=204, headers=headers)  # type: ignore[return-value]
    return JSONResponse(rec.response_body, status_code=rec.response_status, headers=headers)


async def begin_idempotent(p: Principal, request: Request, key: uuid.UUID | None, digest: str,
                           early: bool = True) -> Idem | None:
    """Start an idempotent write. Raises `IdempotentReplay` with the stored response if this key already ran.

    `early=False` skips the early lookup: the key and body digest are kept, and the stored response is returned only
    by `route_write`, after its guard has run under the route lock (a `/sales` replay that references a payment must
    pass the consent check first, task 24). This early check saves work; the authoritative check runs again inside the transaction (`route_write` after
    the route row is locked; `commit_idempotent` through the unique key), so two concurrent retries can't both
    run the change."""
    if key is None:
        return None
    idem = Idem(endpoint=f"{request.method} {request.url.path}", key=key, body_hash=digest, actor_id=p.id,
                distributor_id=p.distributor_id)
    if early and (stored := await stored_response(p, idem)) is not None:
        raise IdempotentReplay(stored)
    return idem


def make_record(idem: Idem, status_code: int, body: Any) -> IdempotencyRecord:
    return IdempotencyRecord(
        distributor_id=idem.distributor_id, actor_user_id=idem.actor_id, endpoint=idem.endpoint, key=idem.key,
        body_hash=idem.body_hash, status="completed", response_status=status_code,
        response_body=None if status_code == 204 else jsonable_encoder(body))


IDEMPOTENCY_UNIQUE = "uq_idempotency_record_actor_user_id_endpoint_key"


def _is_idempotency_clash(exc: IntegrityError) -> bool:
    diag = getattr(exc.orig, "diag", None)
    return getattr(diag, "constraint_name", None) == IDEMPOTENCY_UNIQUE


async def commit_idempotent(p: Principal, idem: Idem | None, body: Any, status_code: int) -> None:
    """Commit a write that emits no event, with its idempotency record in the same transaction.

    Two concurrent requests with the same key: Postgres makes the second insert wait for the first transaction,
    then fail on the unique key; the second rolls back its whole change and answers with the stored response.
    `body` is the response model (what the client got), not an ORM row."""
    if idem is not None:
        p.session.add(make_record(idem, status_code, body))
    try:
        await p.session.commit()
    except IntegrityError as exc:
        await p.session.rollback()
        if idem is not None and _is_idempotency_clash(exc):
            stored = await stored_response(p, idem)
            if stored is not None:
                raise IdempotentReplay(stored) from None
        raise


async def replay_after_clash(p: Principal, idem: Idem | None) -> None:
    """After a unique-key clash on a create (and its rollback): if the clash was our own retry, whose first
    request committed meanwhile, answer with its stored response instead of a 409."""
    if idem is not None and (stored := await stored_response(p, idem)) is not None:
        raise IdempotentReplay(stored)


def response_status(response: Response | None, default: int) -> int:
    """The status the client will actually get (an endpoint may change it, e.g. 200 for an existing grant)."""
    return response.status_code if response is not None and response.status_code else default


async def route_write(request: Request, p: Principal, route_id: uuid.UUID, mutate: Mutation[T],
                      idem: Idem | None = None, status_code: int = 200, response: Response | None = None,
                      guard: Callable[[], Awaitable[None]] | None = None) -> T:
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
            if guard is not None:
                await guard()  # e.g. consent, checked under the lock before a stored response is returned
            if idem is not None and (replay := await stored_response(p, idem)) is not None:
                await session.rollback()
                raise IdempotentReplay(replay)  # a retry that waited on the route lock while the first finished
            result, drafts = await mutate(route)
            events = append_events(session, p, route, drafts)
            if idem is not None:
                session.add(make_record(idem, response_status(response, status_code), result))
            await session.commit()
            # Still under the route lock, so routes publish in seq order. The broker only enqueues.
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
    from app.realtime.events import EVENT_TYPES

    events = []
    for d in drafts:
        if d.type not in EVENT_TYPES:
            raise ValueError(f"Unknown event type {d.type!r}: add it to app/realtime/events.py")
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
