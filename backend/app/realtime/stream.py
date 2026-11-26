"""What the WebSocket and SSE streams share: who may open a stream, and the gap-free start (ADR-015).

Gap-free start: subscribe to the broker **first**, then read `head_seq`, then replay `last_seq < seq <= head_seq`
from the `event` table. Anything committed after the head read is published after the subscription existed,
so it is in the live queue; anything at or below the head is in the replay or the client's snapshot. The live
loop skips `seq <= cursor`, so nothing arrives twice and nothing is missed.
"""
from __future__ import annotations

import uuid
from dataclasses import dataclass
from typing import Any, Literal

import sqlalchemy as sa
from sqlalchemy import func
from sqlmodel import select

from app.authz import DRIVER, HELPER, OFFICE, OWNER, Principal, load_principal
from app.db import sessionmaker
from app.errors import ApiError
from app.models.enums import Role
from app.models.tables import Event, Route, Shop
from app.realtime.events import freeze
from app.realtime.projection import Audience, Viewer, project

REPLAY_MAX = 500
HEARTBEAT_S = 15.0

Kind = Literal["route", "shop"]


class StreamDenied(Exception):
    """Why a stream can't open. `close_code` is the WebSocket close code; `status` the HTTP status."""

    def __init__(self, status: int, code: str) -> None:
        self.status = status
        self.code = code
        self.close_code = {401: 4401, 403: 4403, 404: 4404}.get(status, 4400)


@dataclass(frozen=True)
class StreamKey:
    kind: Kind
    id: uuid.UUID


async def viewer_for(p: Principal, key: StreamKey) -> Viewer:
    """Who this user is on this stream. Same rules as REST: outside the tenant or scope → 404; a visible stream
    the role may not use → 403. Scope comes from `user_scope`, read now."""
    if key.kind == "route":
        route = await p.session.get(Route, key.id)
        if route is None or route.distributor_id != p.distributor_id:
            raise StreamDenied(404, "not_found")
        if p.role in OFFICE:
            aud = Audience.admin if p.role == Role.distributor_admin else Audience.accountant
            return Viewer(aud, f"route:{route.id}", p.id, route.id)
        if p.role == DRIVER and route.id in p.route_ids:
            return Viewer(Audience.driver, f"delivery:{route.id}", p.id, route.id)
        raise StreamDenied(404, "not_found")
    shop = await p.session.get(Shop, key.id)
    if shop is None or shop.distributor_id != p.distributor_id:
        raise StreamDenied(404, "not_found")
    visible = p.role in OFFICE or (p.role == DRIVER and shop.route_id in p.route_ids) or shop.id in p.shop_ids
    if not visible:
        raise StreamDenied(404, "not_found")
    # A shop's stream carries its bills: only its owner and counter helpers (§8.1). JanAI Café helpers do
    # onboarding and stock counts from REST and get no stream.
    if p.role not in (OWNER, HELPER) or p.is_cafe_helper:
        raise StreamDenied(403, "forbidden")
    return Viewer(Audience.shop, f"shop:{shop.id}", p.id, shop.route_id, shop.id)


async def authorize(token: str, key: StreamKey) -> Viewer:
    """Check the token and the stream in a short session of its own (streams never hold a pooled connection)."""
    async with sessionmaker()() as session:
        try:
            p = await load_principal(session, token)
        except ApiError as e:
            raise StreamDenied(e.problem.status, e.problem.code) from None
        return await viewer_for(p, key)


async def still_allowed(token: str, key: StreamKey, viewer: Viewer) -> bool:
    """Heartbeat backstop: same user, same audience, same route. A shop that moved route ends its stream."""
    try:
        again = await authorize(token, key)
    except StreamDenied:
        return False
    return again == viewer


@dataclass
class Backlog:
    head_seq: int
    events: list[dict[str, Any]]  # projected, in seq order
    resync: bool


async def backlog(viewer: Viewer, last_seq: int | None) -> Backlog:
    """The head cursor and, if the client has a cursor, what it missed. Call after subscribing."""
    async with sessionmaker()() as session:
        head = (await session.exec(select(Route.event_seq).where(Route.id == viewer.route_id))).one()
        if last_seq is None or last_seq == head:
            return Backlog(head, [], resync=False)
        oldest = (await session.exec(select(func.min(Event.seq)).where(Event.route_id == viewer.route_id))).one()
        # Ahead of the server (a reset or another database), or older than what is kept: start again.
        if last_seq > head or oldest is None or last_seq < oldest - 1:
            return Backlog(head, [], resync=True)
        rows = (await session.exec(
            select(Event).where(Event.route_id == viewer.route_id, Event.seq > last_seq, Event.seq <= head,
                                sa.literal(viewer.channel) == sa.any_(Event.audiences))
            .order_by(Event.seq).limit(REPLAY_MAX + 1))).all()
    if len(rows) > REPLAY_MAX:
        return Backlog(head, [], resync=True)
    out = [e for e in (project(freeze(r), viewer) for r in rows) if e is not None]
    return Backlog(head, out, resync=False)


async def page(viewer: Viewer, after_seq: int, limit: int) -> tuple[list[dict[str, Any]], int, int, bool]:
    """Events after a cursor for the JSON catch-up endpoint: (events, head_seq, next cursor, resync)."""
    async with sessionmaker()() as session:
        head = (await session.exec(select(Route.event_seq).where(Route.id == viewer.route_id))).one()
        oldest = (await session.exec(select(func.min(Event.seq)).where(Event.route_id == viewer.route_id))).one()
        if after_seq > head or (after_seq < head and (oldest is None or after_seq < oldest - 1)):
            return [], head, head, True
        rows = (await session.exec(
            select(Event).where(Event.route_id == viewer.route_id, Event.seq > after_seq, Event.seq <= head,
                                sa.literal(viewer.channel) == sa.any_(Event.audiences))
            .order_by(Event.seq).limit(limit))).all()
    cursor = rows[-1].seq if len(rows) == limit else head
    return [e for e in (project(freeze(r), viewer) for r in rows) if e is not None], head, cursor, False
