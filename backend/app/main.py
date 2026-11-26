"""Stockbridge API.

Run from backend/:  uv run uvicorn app.main:app --reload    (needs backend/.env: see .env.example)
The contract is generated from this app into backend/openapi.json (scripts/gen-api-clients.sh).
"""
from __future__ import annotations

from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app import errors, legacy
from app.api import auth, consents, demo, org, sales, stock
from app.config import get_settings
from app.db import dispose
from app.writes import no_publish

DESCRIPTION = """REST contract for the Stockbridge shop app, delivery app and distributor dashboard.

**Errors** are RFC 9457 `application/problem+json` with a stable `code`.
**Auth:** `Authorization: Bearer <jwt>` from `POST /v1/auth/otp/verify`. The token holds only the user, the
distributor and the role; which shops or routes a user can reach is read from the server on every request.
Ids outside the caller's tenant or scope return 404.
**Idempotency:** writes a phone may retry from its outbox accept an `Idempotency-Key` (UUID).
**Simulated:** the OTP in demo mode, the Tally/Busy import and the demo reset are simulated and say so in
their responses. Seeded data is synthetic (`synthetic: true` on `/v1/me`).
"""


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    get_settings().check()
    app.state.route_locks = {}
    app.state.publish = no_publish
    yield
    await dispose()


def create_app() -> FastAPI:
    app = FastAPI(title="Stockbridge API", version="0.12.0", description=DESCRIPTION, lifespan=lifespan,
                  servers=[{"url": "/", "description": "This server"}])
    errors.install(app)
    for module in (auth, org, stock, consents, sales, demo):
        app.include_router(module.router)
    app.include_router(legacy.router)
    return app


app = create_app()
