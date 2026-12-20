"""Stockbridge API.

Run from backend/:  uv run uvicorn app.main:app --reload    (needs backend/.env: see .env.example)
The contract is generated from this app into backend/openapi.json (scripts/gen-api-clients.sh).
"""
from __future__ import annotations

import asyncio
import contextlib
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app import errors, legacy
from app.agent import worker as agent_worker
from app.api import (
    agent,
    auth,
    bills,
    consents,
    counter,
    delivery,
    demo,
    devices,
    documents,
    evals,
    messages,
    org,
    sales,
    shopbooks,
    shopview,
    speech,
    stock,
    stock_intake,
    stock_intake_bill_photo,
    stock_intake_voice,
    twin,
    whatif,
    whatsapp_help,
    whatsapp_inbound,
    whatsapp_write,
)
from app.config import get_settings
from app.db import dispose
from app.limits import BodySizeLimit
from app.realtime import housekeeping, routes
from app.realtime.hub import LocalBroker
from app.realtime.push import PushDispatcher, build_sender

DESCRIPTION = """REST contract for the Stockbridge shop app, delivery app and distributor dashboard.

**Errors** are RFC 9457 `application/problem+json` with a stable `code`.
**Auth:** `Authorization: Bearer <jwt>` from `POST /v1/auth/otp/verify`. The token holds only the user, the
distributor and the role; which shops or routes a user can reach is read from the server on every request.
Ids outside the caller's tenant or scope return 404.
**Idempotency:** every write accepts an `Idempotency-Key` (UUID); a retry with the same key and body gets the
first response back (`Idempotent-Replayed: true`) and the change happens once. Keys are kept 7 days.
**Live updates:** WebSocket `/v1/ws/route/{route_id}` (dashboard, delivery app) and `/v1/ws/shop/{shop_id}`
(shop app). First message `{"type":"auth","token":"…","last_seq":n}`; the server replays what was missed, sends
`ready` (or `resync`), then live `EventOut` messages and a `ping` every 15 s. SSE fallback with the same stream
at `/v1/routes/{route_id}/events/stream`. FCM data messages for `request.created`, `route.updated` and
`sale.needs_answer` (ids and a deep link only).
**Counter capture:** Auto mode streams 16 kHz PCM to `WS /v1/ws/speech/{shop_id}` (Sarvam, audio never stored)
or posts on-device text to `/v1/counter/{shop_id}/heard`; a UPI notification (`/v1/payments/notification`) closes
the bill when the items add up to the amount. Manual mode: `POST /v1/sales`. One tap: `/v1/sales/{id}/answer`.
**Simulated:** the OTP in demo mode, the Tally/Busy import and the demo reset are simulated and say so in
their responses. Seeded data is synthetic (`synthetic: true` on `/v1/me`).
"""


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    settings = get_settings()
    settings.check()
    from messaging import whatsapp

    whatsapp.configure(settings.whatsapp_bridge_url, settings.whatsapp_bridge_token)
    broker = LocalBroker()
    app.state.route_locks = {}
    app.state.broker = broker
    app.state.publish = broker.publish
    dispatcher = PushDispatcher(broker, build_sender(settings.fcm_credentials_file))
    tasks = [asyncio.create_task(dispatcher.run()), asyncio.create_task(housekeeping.run()),
             asyncio.create_task(agent_worker.run(app.state))]
    yield
    dispatcher.close()
    for t in tasks:
        t.cancel()
    for t in tasks:
        with contextlib.suppress(asyncio.CancelledError):
            await t
    await dispose()


def create_app() -> FastAPI:
    app = FastAPI(title="Stockbridge API", version="0.16.0", description=DESCRIPTION, lifespan=lifespan,
                  servers=[{"url": "/", "description": "This server"}])
    errors.install(app)
    app.add_middleware(BodySizeLimit)  # p88: 413 before a too-large body is read (1 MB; 8 MB for photos and files)
    for module in (auth, org, stock, consents, sales, counter, bills, speech, devices, agent, delivery, messages, documents,
                   shopbooks, shopview, stock_intake, stock_intake_voice, stock_intake_bill_photo, twin, whatif,
                   whatsapp_help,
                   whatsapp_inbound,
                   whatsapp_write,
                   evals, demo, routes):
        app.include_router(module.router)
    app.include_router(legacy.router)
    return app


app = create_app()
