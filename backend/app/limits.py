"""p88: small in-process guards for the one API instance (ADR-010).

- `Gate`: at most N slow jobs at once (bill-photo reading, what-if). A request waits a few seconds for a free slot,
  then gets 503 `busy`, so one slow photo can't pile up workers or database connections.
- `RateLimit`: a sliding window per key (a user, or a client address), 429 with Retry-After when full. Only the
  paid or heavy endpoints use it; the counter's heard and parse endpoints never do.
- `BodySizeLimit`: ASGI middleware, 413 before a too-large body is read into memory.
"""
from __future__ import annotations

import asyncio
import time
from collections import OrderedDict, deque
from collections.abc import Awaitable, Callable
from typing import Any, TypeVar

from app.errors import PROBLEM, ApiError

T = TypeVar("T")


class Gate:
    def __init__(self, slots: int, wait_s: float = 8.0) -> None:
        self.slots, self.wait_s = slots, wait_s
        self._sem: asyncio.Semaphore | None = None

    def _semaphore(self) -> asyncio.Semaphore:
        if self._sem is None:  # made lazily, on the running loop
            self._sem = asyncio.Semaphore(self.slots)
        return self._sem

    async def run(self, job: Callable[[], Awaitable[T]]) -> T:
        sem = self._semaphore()
        try:
            await asyncio.wait_for(sem.acquire(), timeout=self.wait_s)
        except TimeoutError:
            raise ApiError(503, "busy", "Busy with other photos right now", "Try again in a few seconds.",
                           headers={"Retry-After": "5"}) from None
        try:
            return await job()
        finally:
            sem.release()


class RateLimit:
    """`limit` hits per `window_s` per key. Keys idle past the window are dropped; at most `max_keys` are kept."""

    def __init__(self, limit: int, window_s: float, max_keys: int = 10_000) -> None:
        self.limit, self.window_s, self.max_keys = limit, window_s, max_keys
        self._hits: OrderedDict[str, deque[float]] = OrderedDict()

    def hit(self, key: str, now: float | None = None) -> None:
        now = time.monotonic() if now is None else now
        q = self._hits.pop(key, None) or deque()
        while q and now - q[0] >= self.window_s:
            q.popleft()
        if len(q) >= self.limit:
            self._hits[key] = q
            raise ApiError(429, "too_many_requests", "Too many requests", "Wait a little and try again.",
                           headers={"Retry-After": str(int(self.window_s - (now - q[0])) + 1)})
        q.append(now)
        self._hits[key] = q  # most recent last
        while len(self._hits) > self.max_keys:
            self._hits.popitem(last=False)

    def clear(self) -> None:
        self._hits.clear()


def bounded_put(d: OrderedDict, key: Any, value: Any, max_keys: int = 10_000) -> None:
    """Set d[key] as the newest entry and drop the oldest past `max_keys`, so a map keyed by input can't grow forever."""
    d.pop(key, None)
    d[key] = value
    while len(d) > max_keys:
        d.popitem(last=False)


# Shared gates and limits (one process).
VISION_GATE = Gate(2)
WHATIF_GATE = Gate(2)
BILL_PHOTO_PER_USER = RateLimit(20, 60.0)
WHATIF_PER_USER = RateLimit(10, 60.0)

DEFAULT_BODY_MAX = 1 * 1024 * 1024
UPLOAD_BODY_MAX = 8 * 1024 * 1024
# Endpoints that take a photo or a file: a 5 MB image is about 7 MB as base64 JSON.
UPLOAD_SUFFIXES = ("/stock-intake/bill-photo/image", "/inbound/whatsapp/bill", "/stock-intake/workbook",
                   "/imports/tally", "/imports/sample-bill")


def body_limit_for(path: str) -> int:
    return UPLOAD_BODY_MAX if path.endswith(UPLOAD_SUFFIXES) else DEFAULT_BODY_MAX


class BodySizeLimit:
    """413 for a body over its path's limit: by Content-Length up front, or while streaming when there is none."""

    def __init__(self, app: Any) -> None:
        self.app = app

    async def __call__(self, scope: dict, receive: Callable, send: Callable) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return
        limit = body_limit_for(scope.get("path", ""))
        length = dict(scope.get("headers") or []).get(b"content-length")
        if length is not None and length.isdigit() and int(length) > limit:
            await _too_large(send, limit)
            return
        seen = 0
        started = False

        async def counted() -> dict:
            nonlocal seen
            msg = await receive()
            if msg["type"] == "http.request":
                seen += len(msg.get("body", b""))
                if seen > limit:
                    raise _BodyTooLarge
            return msg

        async def tracked_send(msg: dict) -> None:
            nonlocal started
            if msg["type"] == "http.response.start":
                started = True
            await send(msg)

        try:
            await self.app(scope, counted, tracked_send)
        except _BodyTooLarge:
            if not started:
                await _too_large(send, limit)


class _BodyTooLarge(Exception):
    pass


async def _too_large(send: Callable, limit: int) -> None:
    import json

    body = json.dumps({"type": "about:blank", "title": "The request is too large", "status": 413,
                       "code": "payload_too_large", "detail": f"At most {limit // (1024 * 1024)} MB"}).encode()
    await send({"type": "http.response.start", "status": 413,
                "headers": [(b"content-type", PROBLEM.encode()), (b"content-length", str(len(body)).encode())]})
    await send({"type": "http.response.body", "body": body})
