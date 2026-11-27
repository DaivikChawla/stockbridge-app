"""Helpers for tests against a live server: sign in, open streams, read events, write events."""
from __future__ import annotations

import asyncio
import contextlib
import json
from collections.abc import AsyncIterator
from dataclasses import dataclass, field
from datetime import UTC, datetime
from typing import Any

import httpx
from websockets.asyncio.client import ClientConnection, connect
from websockets.exceptions import ConnectionClosed


@dataclass
class Sock:
    ws: ClientConnection
    first: dict[str, Any]  # the ready or resync message
    before: list[dict[str, Any]]  # events replayed before it

    async def next(self, timeout: float = 3.0) -> dict[str, Any]:
        """The next event (skips pings)."""
        while True:
            msg = json.loads(await asyncio.wait_for(self.ws.recv(), timeout))
            if msg["type"] not in ("ping", "pong"):
                return msg

    async def take(self, n: int, timeout: float = 3.0) -> list[dict[str, Any]]:
        return [await self.next(timeout) for _ in range(n)]

    async def quiet(self, seconds: float = 0.6) -> list[dict[str, Any]]:
        """Everything except pings that arrives within `seconds` (expected: nothing)."""
        got: list[dict[str, Any]] = []
        with contextlib.suppress(TimeoutError):
            async with asyncio.timeout(seconds):
                while True:
                    got.append(await self.next(seconds))
        return got

    async def closed_with(self, timeout: float = 3.0) -> int | None:
        try:
            async with asyncio.timeout(timeout):
                while True:
                    await self.ws.recv()
        except ConnectionClosed as e:
            return e.rcvd.code if e.rcvd else None
        return None

    async def close(self) -> None:
        await self.ws.close()


@dataclass
class Live:
    app: Any
    broker: Any
    port: int
    http: httpx.AsyncClient
    tokens: dict[str, str] = field(default_factory=dict)

    @classmethod
    @contextlib.asynccontextmanager
    async def open(cls, app: Any, broker: Any, port: int) -> AsyncIterator[Live]:
        async with httpx.AsyncClient(base_url=f"http://127.0.0.1:{port}", timeout=10) as http:
            yield cls(app, broker, port, http)

    async def token(self, phone: str) -> str:
        if phone not in self.tokens:
            r = await self.http.post("/v1/auth/otp/verify", json={"phone": phone, "code": "123456"})
            assert r.status_code == 200, r.text
            self.tokens[phone] = r.json()["token"]
        return self.tokens[phone]

    async def h(self, phone: str) -> dict[str, str]:
        return {"Authorization": f"Bearer {await self.token(phone)}"}

    async def raw(self, path: str, first: dict[str, Any] | str | None) -> ClientConnection:
        ws = await connect(f"ws://127.0.0.1:{self.port}{path}")
        if first is not None:
            await ws.send(first if isinstance(first, str) else json.dumps(first))
        return ws

    async def ws(self, path: str, phone: str, last_seq: int | None = None, route_id: Any = None) -> Sock:
        ws = await self.raw(path, {"type": "auth", "token": await self.token(phone), "last_seq": last_seq,
                                   "route_id": str(route_id) if route_id else None})
        before = []
        while True:
            msg = json.loads(await asyncio.wait_for(ws.recv(), 5))
            if msg["type"] in ("ready", "resync"):
                return Sock(ws, msg, before)
            before.append(msg)

    async def count(self, phone: str, lot_id: Any, qty: int, key: str | None = None) -> httpx.Response:
        """A stock count: emits `stock.changed` when it changes the lot."""
        headers = await self.h(phone)
        if key:
            headers["Idempotency-Key"] = key
        return await self.http.post("/v1/stock-counts", headers=headers, json={
            "lot_id": str(lot_id), "counted_qty": qty, "observed_at": datetime.now(UTC).isoformat()})

    async def emit(self, drafts: list[Any], route_id: Any = None) -> list[Any]:
        """Write synthetic events through the real outbox path (route row lock, seq, commit, publish)."""
        from sqlmodel import select

        from app.db import sessionmaker
        from app.models.tables import Route
        from app.writes import append_events
        from tests.demo_ids import ROUTE_ID

        rid = route_id or ROUTE_ID
        async with self.app.state.route_locks.setdefault(rid, asyncio.Lock()):
            async with sessionmaker()() as s:
                route = (await s.exec(select(Route).where(Route.id == rid).with_for_update())).one()
                evs = append_events(s, None, route, drafts)
                await s.commit()
                await self.app.state.publish(evs)
        return evs
