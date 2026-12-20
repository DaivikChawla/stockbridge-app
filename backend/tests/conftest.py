"""Test setup.

Pure-core tests run anywhere. Database tests need TEST_DATABASE_URL pointing at a disposable Postgres
(local Homebrew/Docker Postgres, or the CI service container). They are skipped without it, and they
refuse to run against Supabase: the suite truncates every table.
"""
from __future__ import annotations

import os
from datetime import date

import pytest

TEST_URL = os.environ.get("TEST_DATABASE_URL", "")
if "supabase" in TEST_URL:
    raise RuntimeError("TEST_DATABASE_URL points at Supabase. Use a disposable local or CI Postgres.")

# Settings for the app under test. Never fall through to backend/.env (it may hold the Supabase URL).
os.environ["DATABASE_URL"] = TEST_URL or "postgresql://tests-without-a-database.invalid/none"
os.environ["JWT_SECRET"] = "test-secret-" + "x" * 40
os.environ["DEMO_MODE"] = "true"
os.environ["DEMO_RESET_ENABLED"] = "true"
# No live LLM or speech calls from tests: tests that need them install fakes (httpx.MockTransport, a local socket).
os.environ["NVIDIA_API_KEY"] = ""
os.environ["SARVAM_API_KEY"] = ""

DEMO_TODAY = date(2026, 12, 12)


def pytest_collection_modifyitems(config, items):
    if TEST_URL:
        return
    skip = pytest.mark.skip(reason="set TEST_DATABASE_URL to a disposable Postgres to run database tests")
    for item in items:
        if "db" in item.keywords:
            item.add_marker(skip)


@pytest.fixture(scope="session")
def migrated():
    """Bring the test database to the latest schema once per run."""
    from alembic import command
    from sqlalchemy import create_engine, text

    from app.config import async_url

    eng = create_engine(async_url(TEST_URL))
    with eng.begin() as conn:
        conn.execute(text("DROP SCHEMA public CASCADE; CREATE SCHEMA public"))
    eng.dispose()
    command.upgrade(alembic_config(), "head")
    return True


def alembic_config():
    from pathlib import Path

    from alembic.config import Config

    cfg = Config(str(Path(__file__).resolve().parents[1] / "alembic.ini"))
    cfg.set_main_option("sqlalchemy.url", TEST_URL)
    return cfg


async def truncate_all() -> None:
    from sqlalchemy import text
    from sqlmodel import SQLModel

    from app.db import sessionmaker

    names = ", ".join(f'"{t.name}"' for t in SQLModel.metadata.sorted_tables)
    async with sessionmaker()() as s:
        await s.exec(text(f"TRUNCATE {names} CASCADE"))
        await s.commit()


@pytest.fixture
async def db(migrated):
    await truncate_all()
    yield


@pytest.fixture
async def seeded(db):
    from app.db import sessionmaker
    from app.seed.load import load_demo

    async with sessionmaker()() as s:
        counts = await load_demo(s, DEMO_TODAY)
        await s.commit()
    return counts


@pytest.fixture
async def client():
    import httpx

    from app.main import app
    from app.realtime.hub import LocalBroker

    broker = LocalBroker()
    app.state.route_locks = {}
    app.state.broker = broker
    app.state.publish = broker.publish
    async with httpx.AsyncClient(transport=httpx.ASGITransport(app=app), base_url="http://test") as c:
        yield c


@pytest.fixture(autouse=True)
def _fresh_otp_limiter():
    """The OTP limiter is per process; clear it so one test's wrong codes can't lock a phone for the next."""
    from app.api import auth
    from app.limits import BILL_PHOTO_PER_USER, WHATIF_PER_USER

    auth._sent.clear()
    auth._failed.clear()
    auth._by_address.clear()  # p88: per-address, per-user and per-process limits start empty in each test
    BILL_PHOTO_PER_USER.clear()
    WHATIF_PER_USER.clear()
    yield


@pytest.fixture
def open_all_day(monkeypatch):
    """Offers stay open 12 hours from when they are asked, whatever the wall clock. The demo day is pinned
    (DEMO_TODAY), so on the evening before its van day the real rule (`answer_by`: the van day's IST midnight) closes
    them within hours, and a test that waits 5 or 9 hours for a reminder would see them expire instead."""
    from datetime import timedelta

    from app.agent import service

    monkeypatch.setattr(service, "answer_by", lambda van, now: now + timedelta(hours=12))


@pytest.fixture
def login(client):
    async def _login(phone: str) -> dict[str, str]:
        r = await client.post("/v1/auth/otp/verify", json={"phone": phone, "code": "123456"})
        assert r.status_code == 200, r.text
        return {"Authorization": f"Bearer {r.json()['token']}"}
    return _login


@pytest.fixture
async def live(seeded):
    """The app on a real uvicorn server in the test's loop (port 0), for WebSocket and SSE tests."""
    import asyncio

    import uvicorn

    from app.main import app
    from app.realtime.hub import LocalBroker
    from tests.live import Live

    broker = LocalBroker()
    app.state.route_locks = {}
    app.state.broker = broker
    app.state.publish = broker.publish
    app.state.heartbeat_s = 0.4
    server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=0, lifespan="off", log_level="warning",
                                           timeout_graceful_shutdown=1))
    task = asyncio.create_task(server.serve())
    while not server.started:
        await asyncio.sleep(0.01)
    port = server.servers[0].sockets[0].getsockname()[1]
    async with Live.open(app, broker, port) as lv:
        yield lv
    server.should_exit = True
    await task
    del app.state.heartbeat_s
