"""Live streams: WebSocket, SSE fallback and a JSON catch-up page (ARCHITECTURE §5, ADR-015).

WebSocket protocol (`/v1/ws/route/{route_id}`, `/v1/ws/shop/{shop_id}`):
1. Client, within 10 s: `{"type": "auth", "token": "<jwt>", "last_seq": <int or null>}`. The token is never in
   the URL.
2. Server: the missed events (if `last_seq` was given and the gap can be replayed), then
   `{"type": "ready", "head_seq": n}`, or `{"type": "resync", "head_seq": n}` when it can't (fetch the REST
   state again). Then live events, each an `EventOut`.
3. Server `{"type": "ping", "head_seq": cursor}` every 15 s; the client may send `{"type": "ping"}` and gets
   `{"type": "pong"}`. A client that misses two pings reconnects with its last `seq`.
Close codes: 4400 bad first message, 4401 sign in again, 4403 role can't use this stream, 4404 not found or not
yours, 4408 no auth in time, 4001 access changed (reconnect), 1013 too slow (reconnect and resume).
"""
from __future__ import annotations

import asyncio
import contextlib
import json
import time
import uuid
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Any

from fastapi import APIRouter, Depends, Header, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.responses import StreamingResponse
from fastapi.security import HTTPAuthorizationCredentials

from app.authz import Principal, bearer, principal
from app.errors import ApiError, responses, unauthorized
from app.realtime.events import EventPage
from app.realtime.hub import Broker, Subscription
from app.realtime.projection import Viewer, project
from app.realtime.stream import HEARTBEAT_S, StreamDenied, StreamKey, authorize, backlog, page, viewer_for

router = APIRouter(prefix="/v1", tags=["events"])

AUTH_TIMEOUT_S = 10.0


def _broker(app: Any) -> Broker:
    return app.state.broker


def _heartbeat(app: Any) -> float:
    return getattr(app.state, "heartbeat_s", HEARTBEAT_S)


def _api_error(e: StreamDenied) -> ApiError:
    if e.status == 401:
        return unauthorized(e.code)
    return ApiError(e.status, e.code, "Not found" if e.status == 404 else "Not allowed")


@dataclass
class _Live:
    cursor: int
    reason: str = ""


# ---------------------------------------------------------------- WebSocket


@router.websocket("/ws/route/{route_id}")
async def ws_route(ws: WebSocket, route_id: uuid.UUID) -> None:
    """Dashboard (`route:` projection) and delivery app (`delivery:` projection, assigned drivers only)."""
    await serve_socket(ws, StreamKey("route", route_id))


@router.websocket("/ws/shop/{shop_id}")
async def ws_shop(ws: WebSocket, shop_id: uuid.UUID) -> None:
    """Shop app: the shop's owner and counter helpers. Only events addressed to this shop."""
    await serve_socket(ws, StreamKey("shop", shop_id))


def _first_message(raw: str) -> tuple[str, int | None] | None:
    try:
        msg = json.loads(raw)
    except ValueError:
        return None
    if not isinstance(msg, dict) or msg.get("type") != "auth" or not isinstance(msg.get("token"), str):
        return None
    last = msg.get("last_seq")
    if last is not None and (not isinstance(last, int) or isinstance(last, bool) or last < 0):
        return None
    return msg["token"], last


async def serve_socket(ws: WebSocket, key: StreamKey) -> None:
    await ws.accept()
    try:
        raw = await asyncio.wait_for(ws.receive_text(), AUTH_TIMEOUT_S)
    except TimeoutError:
        await _close(ws, 4408, "auth_timeout")
        return
    except (WebSocketDisconnect, RuntimeError, KeyError):
        return
    first = _first_message(raw)
    if first is None:
        await _close(ws, 4400, "auth_expected")
        return
    token, last_seq = first
    try:
        viewer = await authorize(token, key)
    except StreamDenied as e:
        await _close(ws, e.close_code, e.code)
        return

    sub = _broker(ws.app).subscribe([viewer.channel], user_id=viewer.user_id, shop_id=viewer.shop_id)
    send_lock = asyncio.Lock()

    async def send(msg: dict[str, Any]) -> None:
        async with send_lock:
            await ws.send_json(msg)

    try:
        bl = await backlog(viewer, last_seq)
        for ev in bl.events:
            await send(ev)
        live = _Live(cursor=bl.head_seq)
        await send({"type": "resync" if bl.resync else "ready", "head_seq": bl.head_seq})
        tasks = [asyncio.create_task(_pump(sub, viewer, live, send, token, key, _heartbeat(ws.app))),
                 asyncio.create_task(_listen(ws, send))]
        done, pending = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
        for t in pending:
            t.cancel()
        for t in pending:
            with contextlib.suppress(asyncio.CancelledError, Exception):
                await t
        for t in done:
            if (exc := t.exception()) is not None and not isinstance(exc, WebSocketDisconnect | RuntimeError):
                raise exc
        if live.reason:
            code = {"overflow": 1013, "access_changed": 4001}.get(live.reason)
            if code is None:
                code = int(live.reason) if live.reason.isdigit() else 4001
            await _close(ws, code, live.reason)
    except (WebSocketDisconnect, RuntimeError):
        pass  # the client went away
    finally:
        sub.close()


async def _pump(sub: Subscription, viewer: Viewer, live: _Live, send: Any, token: str, key: StreamKey,
                heartbeat: float) -> None:
    """Live events in seq order, plus a ping and an access re-check every `heartbeat` seconds."""
    next_beat = time.monotonic() + heartbeat
    while True:
        rec = await sub.next(timeout=max(0.0, next_beat - time.monotonic()))
        if rec is None:
            live.reason = sub.reason
            return
        if rec != "idle":
            if rec["seq"] <= live.cursor:
                continue  # already in the replay or the client's snapshot
            live.cursor = rec["seq"]
            if (ev := project(rec, viewer)) is not None:
                await send(ev)
        if time.monotonic() >= next_beat:
            try:
                again = await authorize(token, key)
            except StreamDenied as e:
                live.reason = str(e.close_code)
                return
            if again != viewer:
                live.reason = "access_changed"
                return
            await send({"type": "ping", "head_seq": live.cursor})
            next_beat = time.monotonic() + heartbeat


async def _listen(ws: WebSocket, send: Any) -> None:
    """Client messages: `ping` gets `pong`; anything else is ignored. Returns when the client disconnects."""
    while True:
        raw = await ws.receive_text()
        with contextlib.suppress(ValueError):
            msg = json.loads(raw)
            if isinstance(msg, dict) and msg.get("type") == "ping":
                await send({"type": "pong"})


async def _close(ws: WebSocket, code: int, reason: str) -> None:
    with contextlib.suppress(Exception):
        await ws.close(code=code, reason=reason)


# ---------------------------------------------------------------- SSE fallback


def _sse(event: str, data: dict[str, Any], seq: int | None = None) -> str:
    head = f"id: {seq}\n" if seq is not None else ""
    return f"{head}event: {event}\ndata: {json.dumps(data, separators=(',', ':'), ensure_ascii=False)}\n\n"


def _resume_from(after_seq: int | None, last_event_id: str | None) -> int | None:
    if after_seq is not None:
        return after_seq
    if last_event_id and last_event_id.strip().isdigit():
        return int(last_event_id.strip())
    return None


async def _sse_stream(request: Request, key: StreamKey, after_seq: int | None, last_event_id: str | None,
                      creds: HTTPAuthorizationCredentials | None) -> StreamingResponse:
    # No request-scoped DB session here: a stream must not hold a pooled connection while it is open.
    if creds is None or creds.scheme.lower() != "bearer":
        raise unauthorized()
    token = creds.credentials
    try:
        viewer = await authorize(token, key)
    except StreamDenied as e:
        raise _api_error(e) from None
    start = _resume_from(after_seq, last_event_id)
    broker = _broker(request.app)
    heartbeat = _heartbeat(request.app)

    async def body() -> AsyncIterator[str]:
        sub = broker.subscribe([viewer.channel], user_id=viewer.user_id, shop_id=viewer.shop_id)
        try:
            bl = await backlog(viewer, start)
            yield "retry: 3000\n\n"
            for ev in bl.events:
                yield _sse(ev["type"], ev, ev["seq"])
            live = _Live(cursor=bl.head_seq)
            kind = "resync" if bl.resync else "ready"
            yield _sse(kind, {"type": kind, "head_seq": bl.head_seq}, bl.head_seq)
            next_beat = time.monotonic() + heartbeat
            while True:
                rec = await sub.next(timeout=max(0.0, next_beat - time.monotonic()))
                if rec is None:
                    yield _sse("error", {"type": "error", "code": sub.reason or "closed"})
                    return
                if rec != "idle" and rec["seq"] > live.cursor:
                    live.cursor = rec["seq"]
                    if (ev := project(rec, viewer)) is not None:
                        yield _sse(ev["type"], ev, ev["seq"])
                if time.monotonic() >= next_beat:
                    try:
                        again = await authorize(token, key)
                    except StreamDenied as e:
                        yield _sse("error", {"type": "error", "code": e.code})
                        return
                    if again != viewer:
                        yield _sse("error", {"type": "error", "code": "access_changed"})
                        return
                    yield _sse("ping", {"type": "ping", "head_seq": live.cursor}, live.cursor)
                    next_beat = time.monotonic() + heartbeat
        finally:
            sub.close()

    return StreamingResponse(body(), media_type="text/event-stream",
                             headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})


_SSE_DOC = {200: {"content": {"text/event-stream": {}},
                  "description": "Server-sent events: `id` is the seq; `event` is the type (or ready, resync, ping, "
                                 "error); `data` is an EventOut"},
            **responses(401, 403, 404)}


@router.get("/routes/{route_id}/events/stream", operation_id="stream_route_events", response_class=StreamingResponse,
            responses=_SSE_DOC)
async def stream_route_events(request: Request, route_id: uuid.UUID,
                              after_seq: int | None = Query(None, ge=0, description="Resume after this seq"),
                              last_event_id: str | None = Header(None, description="Standard SSE resume header"),
                              creds: HTTPAuthorizationCredentials | None = Depends(bearer)) -> StreamingResponse:
    """SSE fallback for the dashboard: the same stream as `/v1/ws/route/{route_id}`. Send the token in the
    `Authorization` header (a fetch-based SSE client), never in the URL."""
    return await _sse_stream(request, StreamKey("route", route_id), after_seq, last_event_id, creds)


@router.get("/shops/{shop_id}/events/stream", operation_id="stream_shop_events", response_class=StreamingResponse,
            responses=_SSE_DOC)
async def stream_shop_events(request: Request, shop_id: uuid.UUID,
                             after_seq: int | None = Query(None, ge=0, description="Resume after this seq"),
                             last_event_id: str | None = Header(None, description="Standard SSE resume header"),
                             creds: HTTPAuthorizationCredentials | None = Depends(bearer)) -> StreamingResponse:
    """The same stream as `/v1/ws/shop/{shop_id}`, as server-sent events."""
    return await _sse_stream(request, StreamKey("shop", shop_id), after_seq, last_event_id, creds)


# ---------------------------------------------------------------- JSON catch-up


async def _page(p: Principal, key: StreamKey, after_seq: int, limit: int) -> EventPage:
    try:
        viewer = await viewer_for(p, key)
    except StreamDenied as e:
        raise _api_error(e) from None
    if p.session.in_transaction():
        await p.session.commit()  # release the auth transaction; the page reads in its own session
    events, head, cursor, resync = await page(viewer, after_seq, limit)
    return EventPage(events=events, head_seq=head, cursor=cursor, resync=resync)


@router.get("/routes/{route_id}/events", response_model=EventPage, operation_id="list_route_events",
            responses=responses(401, 403, 404))
async def list_route_events(route_id: uuid.UUID, after_seq: int = Query(0, ge=0), limit: int = Query(100, ge=1, le=500),
                            p: Principal = Depends(principal)) -> EventPage:
    """Events after a cursor, projected for the caller (catch-up and debugging; `scripts/tail-events.sh`)."""
    return await _page(p, StreamKey("route", route_id), after_seq, limit)


@router.get("/shops/{shop_id}/events", response_model=EventPage, operation_id="list_shop_events",
            responses=responses(401, 403, 404))
async def list_shop_events(shop_id: uuid.UUID, after_seq: int = Query(0, ge=0), limit: int = Query(100, ge=1, le=500),
                           p: Principal = Depends(principal)) -> EventPage:
    """A shop's events after a cursor (its owner and counter helpers)."""
    return await _page(p, StreamKey("shop", shop_id), after_seq, limit)
