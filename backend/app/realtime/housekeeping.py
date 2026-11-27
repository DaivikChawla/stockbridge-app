"""Retention (ADR-015): idempotency keys are kept 7 days and events 30 days, then deleted hourly.

A client whose cursor is older than the oldest kept event gets `resync` (app/realtime/stream.py)."""
from __future__ import annotations

import asyncio
import logging
from datetime import timedelta

from sqlalchemy import delete

from app.config import get_settings
from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import Event, IdempotencyRecord

log = logging.getLogger("stockbridge.housekeeping")
EVERY_S = 3600


async def purge_once() -> tuple[int, int]:
    s = get_settings()
    now = utcnow()
    async with sessionmaker()() as session:
        keys = await session.exec(delete(IdempotencyRecord).where(
            IdempotencyRecord.created_at < now - timedelta(hours=s.idempotency_ttl_hours)))
        events = await session.exec(delete(Event).where(
            Event.occurred_at < now - timedelta(days=s.event_retention_days)))
        await session.commit()
    return keys.rowcount or 0, events.rowcount or 0


async def run() -> None:
    while True:
        try:
            keys, events = await purge_once()
            if keys or events:
                log.info("purged %d idempotency keys, %d events", keys, events)
        except Exception:  # noqa: BLE001  retention must never take the API down; try again next hour
            log.exception("housekeeping failed")
        await asyncio.sleep(EVERY_S)
