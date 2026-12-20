"""Demo reset and health."""
from __future__ import annotations

import asyncio
import hmac
import time
from datetime import date, datetime
from functools import lru_cache

from fastapi import APIRouter, Depends, Request
from fastapi.responses import JSONResponse
from sqlalchemy import text
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.authz import ADMIN, Principal, principal
from app.config import get_settings
from app.db import get_session
from app.errors import ApiError, forbidden, not_found, responses
from app.models.tables import Route
from app.schemas import DemoResetOut, Health
from app.seed.load import DISTRIBUTOR_ID, SeedRefused, check_demo_target, load_demo, reset_event
from app.writes import (
    IdempotencyKey,
    IdempotentReplay,
    append_events,
    audit,
    begin_idempotent,
    body_hash,
    make_record,
    route_locks,
    stored_response,
)
from twin.store import IST

router = APIRouter(prefix="/v1")


def _check_reset_guards(request: Request, settings) -> None:
    """p88: the optional reset secret and cooldown. Both are off unless set on the server."""
    if settings.demo_reset_secret:
        sent = request.headers.get("x-demo-reset-secret", "")
        if not hmac.compare_digest(sent.encode(), settings.demo_reset_secret.encode()):
            raise forbidden("This reset needs the team's reset secret.")
    if settings.demo_reset_cooldown_s > 0:
        last = getattr(request.app.state, "last_demo_reset", None)
        wait = settings.demo_reset_cooldown_s - (time.monotonic() - last) if last is not None else 0
        if wait > 0:
            raise ApiError(429, "too_many_requests", "The demo was reset a moment ago", "Wait a few seconds.",
                           headers={"Retry-After": str(int(wait) + 1)})


@router.post("/demo/reset", response_model=DemoResetOut, tags=["demo"], operation_id="reset_demo",
             responses=responses(401, 403, 404, 409))
async def reset_demo(request: Request, today: date | None = None, idempotency_key: IdempotencyKey = None,
                     p: Principal = Depends(principal)) -> DemoResetOut:
    """**Simulated** demo data: reload the Bengaluru demo route. Only with `DEMO_MODE` and `DEMO_RESET_ENABLED` on,
    only the demo distributor's admin, and only when that tenant is marked synthetic (409 otherwise, before any delete).

    Every route of the distributor is locked (in id order) for the one transaction, and each gets a
    `demo.reset` event so clients drop their caches and re-fetch.
    """
    settings = get_settings()
    if not settings.demo_mode or not settings.demo_reset_enabled or p.distributor_id != DISTRIBUTOR_ID:
        raise not_found("endpoint")
    p.require(ADMIN)
    _check_reset_guards(request, settings)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(str(today)))
    day = today or datetime.now(IST).date()
    route_ids = sorted((await p.session.exec(select(Route.id).where(Route.distributor_id == p.distributor_id))).all())
    locks = [route_locks(request).setdefault(r, asyncio.Lock()) for r in route_ids]
    for lock in locks:
        await lock.acquire()
    try:
        try:
            routes = (await p.session.exec(select(Route).where(Route.id.in_(route_ids))
                                           .order_by(Route.id).with_for_update()
                                           .execution_options(populate_existing=True))).all()
            if idem is not None and (stored := await stored_response(p, idem)) is not None:
                raise IdempotentReplay(stored)  # a retry that waited for the first reset
            try:
                await check_demo_target(p.session)  # before anything is deleted
            except SeedRefused as e:
                raise ApiError(409, "not_a_demo_database", str(e)) from None
            counts = await load_demo(p.session, day, with_books=True)
            events = []
            for route in routes:
                events += append_events(p.session, p, route, [await reset_event(p.session, route)])
            audit(p.session, p.distributor_id, p.id, "demo.reset", "distributor", p.distributor_id,
                  {"today": day.isoformat(), "simulated": True})
            out = DemoResetOut(today=day, counts=counts)
            if idem is not None:
                p.session.add(make_record(idem, 200, out))
            await p.session.commit()
            await request.app.state.publish(events)  # before the locks are released: seq order
            request.app.state.last_demo_reset = time.monotonic()
        except BaseException:
            await p.session.rollback()
            raise
    finally:
        for lock in reversed(locks):
            lock.release()
    return out


@router.get("/healthz", response_model=Health, tags=["health"], operation_id="health")
async def health(session: AsyncSession = Depends(get_session)) -> Health:
    try:
        await session.exec(text("SELECT 1"))
        return Health(status="ok", database=True)
    except Exception:  # noqa: BLE001  health must answer even when the database doesn't
        return Health(status="ok", database=False)


@router.get("/readyz", response_model=Health, tags=["health"], operation_id="ready",
            responses={503: {"model": Health, "description": "The database can't be reached or is behind the code"}})
async def ready(session: AsyncSession = Depends(get_session)) -> Health | JSONResponse:
    """Readiness for a deploy or a demo: 503 when the database can't be reached or its migrations are behind the code
    (`schema_current`). `/healthz` stays the liveness check (always 200), so a short database blip doesn't make
    App Service restart a healthy process."""
    try:
        version = (await session.exec(text("SELECT version_num FROM alembic_version"))).first()
    except Exception:  # noqa: BLE001
        return JSONResponse(status_code=503, content=Health(status="unavailable", database=False).model_dump())
    current = version is not None and version[0] == alembic_head()
    if not current:
        return JSONResponse(status_code=503, content=Health(status="unavailable", database=True,
                                                            schema_current=False).model_dump())
    return Health(status="ok", database=True, schema_current=True)


@lru_cache
def alembic_head() -> str | None:
    from alembic.config import Config
    from alembic.script import ScriptDirectory

    from app.config import BACKEND
    return ScriptDirectory.from_config(Config(str(BACKEND / "alembic.ini"))).get_current_head()
