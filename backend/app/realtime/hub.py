"""The broker: fans committed events out to live streams (ARCHITECTURE §5, ADR-010, ADR-015).

`publish` is called by `app/writes.py` under the route lock right after the commit, so it only enqueues: no
socket I/O, no awaits that could block the lock. Each subscriber has a bounded queue; a slow one is marked
overflowed and its stream closes, and the client resumes from its last `seq` (replay comes from Postgres).

`Broker` is the seam for more than one API process: a broker over Postgres LISTEN/NOTIFY or Redis pub/sub can
implement the same calls.
Replay already reads the `event` table, so only live fan-out would move.
"""
from __future__ import annotations

import asyncio
import uuid
from collections import defaultdict
from collections.abc import Iterable
from typing import Any, Literal, Protocol

from app.realtime.events import freeze

QUEUE_MAX = 1000
STREAMS_PER_USER = 10  # p88: generous: a dashboard with a few tabs plus a phone reconnecting
STREAMS_TOTAL = 200


class Subscription:
    """A live stream's inbox: events for its channels, in publish order (= seq order per route)."""

    def __init__(self, broker: LocalBroker, channels: frozenset[str] | None, maxsize: int,
                 user_id: uuid.UUID | None, shop_id: uuid.UUID | None, types: frozenset[str] | None = None) -> None:
        self._broker = broker
        self.channels = channels  # None = every channel (the push dispatcher)
        self.types = types  # None = every type
        self.user_id = user_id
        self.shop_id = shop_id
        self.queue: asyncio.Queue[dict[str, Any]] = asyncio.Queue(maxsize)
        # Set when the stream must end: the queue overflowed, or the user's access changed (evict).
        self.closed = asyncio.Event()
        self.reason = ""

    def offer(self, rec: dict[str, Any]) -> None:
        if self.closed.is_set() or (self.types is not None and rec["type"] not in self.types):
            return  # nothing after a gap: the client resumes from its cursor instead
        try:
            self.queue.put_nowait(rec)
        except asyncio.QueueFull:
            self.end("overflow")

    def end(self, reason: str) -> None:
        if not self.closed.is_set():
            self.reason = reason
            self.closed.set()

    async def next(self, timeout: float | None = None) -> dict[str, Any] | None | Literal["idle"]:
        """The next event; None once the subscription has ended; "idle" if `timeout` passed first."""
        if self.closed.is_set():
            return None
        get = asyncio.ensure_future(self.queue.get())
        stop = asyncio.ensure_future(self.closed.wait())
        try:
            await asyncio.wait({get, stop}, timeout=timeout, return_when=asyncio.FIRST_COMPLETED)
        finally:
            for f in (get, stop):
                if not f.done():
                    f.cancel()  # a cancelled Queue.get leaves its item in the queue
        if self.closed.is_set():
            return None
        if get.done() and not get.cancelled():
            return get.result()
        return "idle"

    def close(self) -> None:
        self.end("closed")
        self._broker.unsubscribe(self)


class Broker(Protocol):
    async def publish(self, events: Iterable[Any]) -> None: ...
    def subscribe(self, channels: Iterable[str] | None, *, maxsize: int | None = None,
                  user_id: uuid.UUID | None = None, shop_id: uuid.UUID | None = None,
                  types: Iterable[str] | None = None) -> Subscription: ...
    def evict(self, *, user_id: uuid.UUID | None = None, shop_id: uuid.UUID | None = None) -> int: ...


class LocalBroker:
    """In-process broker for the single API process (ADR-010)."""

    def __init__(self) -> None:
        self._by_channel: dict[str, set[Subscription]] = defaultdict(set)
        self._taps: set[Subscription] = set()
        # Insertion-ordered (oldest first), so the stream caps end the oldest stream, never refuse a new one.
        self._all: dict[Subscription, None] = {}

    async def publish(self, events: Iterable[Any]) -> None:
        for ev in events:
            rec = ev if isinstance(ev, dict) else freeze(ev)
            seen: set[int] = set()
            for ch in rec["audiences"]:
                for sub in tuple(self._by_channel.get(ch, ())):
                    if id(sub) not in seen:
                        seen.add(id(sub))
                        sub.offer(rec)
            for tap in tuple(self._taps):
                tap.offer(rec)

    def subscribe(self, channels: Iterable[str] | None, *, maxsize: int | None = None,
                  user_id: uuid.UUID | None = None, shop_id: uuid.UUID | None = None,
                  types: Iterable[str] | None = None) -> Subscription:
        sub = Subscription(self, None if channels is None else frozenset(channels),
                           QUEUE_MAX if maxsize is None else maxsize, user_id, shop_id,
                           None if types is None else frozenset(types))
        if sub.channels is None:
            self._taps.add(sub)
        else:
            for ch in sub.channels:
                self._by_channel[ch].add(sub)
        self._all[sub] = None
        if sub.channels is not None:
            self._cap(sub)
        return sub

    def _cap(self, new: Subscription) -> None:
        """p88: at most STREAMS_PER_USER live streams per user and STREAMS_TOTAL in all. A new stream always opens;
        the oldest one over the cap ends (its client was most likely gone already) and would reconnect if not."""
        live = [s for s in self._all if s.channels is not None and s is not new and not s.closed.is_set()]
        mine = [s for s in live if new.user_id is not None and s.user_id == new.user_id]
        for old in mine[:max(0, len(mine) + 1 - STREAMS_PER_USER)]:
            old.end("overflow")
            live.remove(old)
        for old in live[:max(0, len(live) + 1 - STREAMS_TOTAL)]:
            old.end("overflow")

    def unsubscribe(self, sub: Subscription) -> None:
        self._taps.discard(sub)
        self._all.pop(sub, None)
        for ch in sub.channels or ():
            subs = self._by_channel.get(ch)
            if subs is not None:
                subs.discard(sub)
                if not subs:
                    del self._by_channel[ch]

    def evict(self, *, user_id: uuid.UUID | None = None, shop_id: uuid.UUID | None = None) -> int:
        """End the streams of a user whose role, scope or account changed, or of a shop that moved route, at once.
        Their clients reconnect and are authorised again from the database."""
        n = 0
        for sub in tuple(self._all):
            if sub.channels is None:
                continue
            if (user_id is not None and sub.user_id == user_id) or (shop_id is not None and sub.shop_id == shop_id):
                sub.end("access_changed")
                n += 1
        return n

    @property
    def stream_count(self) -> int:
        return sum(1 for s in self._all if s.channels is not None)
