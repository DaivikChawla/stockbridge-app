"""Async engine, sessions and the tenant guard.

The tenant guard: when a request has signed in, its session carries `info["distributor_id"]`, and every
ORM SELECT, UPDATE and DELETE in that session gets `distributor_id = :that` added for every tenant table it touches. An
endpoint that forgets its tenant filter still can't read another distributor's rows. Endpoints still
filter explicitly; this is the second lock. (RLS in Postgres only closes Supabase's Data API; the API
connects as the table owner. See docs/DECISIONS.md ADR-014.)
"""
from __future__ import annotations

import uuid
from collections.abc import AsyncIterator

from sqlalchemy import event
from sqlalchemy.ext.asyncio import AsyncEngine, async_sessionmaker, create_async_engine
from sqlalchemy.orm import Session, with_loader_criteria
from sqlmodel.ext.asyncio.session import AsyncSession

from app.config import get_settings
from app.models.base import Tenant
from app.models.tables import Distributor

TENANT_KEY = "distributor_id"


@event.listens_for(Session, "do_orm_execute")
def _tenant_guard(state) -> None:
    did = state.session.info.get(TENANT_KEY)
    if did is None or not (state.is_select or state.is_update or state.is_delete) \
            or state.is_column_load or state.is_relationship_load:
        return
    opts = []
    for mapper in state.all_mappers:
        cls = mapper.class_
        if cls is Distributor:
            opts.append(with_loader_criteria(Distributor, lambda c: c.id == did, include_aliases=True))
        elif issubclass(cls, Tenant):
            opts.append(with_loader_criteria(cls, lambda c: c.distributor_id == did, include_aliases=True))
    if opts:
        state.statement = state.statement.options(*opts)


def bind_tenant(session: AsyncSession, distributor_id: uuid.UUID) -> None:
    session.sync_session.info[TENANT_KEY] = distributor_id


_engine: AsyncEngine | None = None
_sessions: async_sessionmaker[AsyncSession] | None = None


def engine() -> AsyncEngine:
    global _engine, _sessions
    if _engine is None:
        s = get_settings()
        _engine = create_async_engine(s.sqlalchemy_url, pool_size=s.db_pool_size, max_overflow=s.db_max_overflow,
                                      pool_pre_ping=True)
        _sessions = async_sessionmaker(_engine, class_=AsyncSession, expire_on_commit=False)
    return _engine


def sessionmaker() -> async_sessionmaker[AsyncSession]:
    engine()
    assert _sessions is not None
    return _sessions


async def dispose() -> None:
    global _engine, _sessions
    if _engine is not None:
        await _engine.dispose()
    _engine, _sessions = None, None


async def get_session() -> AsyncIterator[AsyncSession]:
    """One session per request. Socket handlers (prompt 13) must open their own short sessions."""
    async with sessionmaker()() as session:
        yield session
