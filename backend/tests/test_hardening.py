"""p88: guards that keep one slow or oversized request from hurting the live demo. All defaults are generous."""
import asyncio
import io
import uuid

import pytest

from app.api import auth
from app.config import get_settings
from app.errors import ApiError
from app.limits import UPLOAD_BODY_MAX, Gate, RateLimit, body_limit_for
from app.realtime.hub import STREAMS_PER_USER, LocalBroker
from capture.bill_photo import ocr_image_bytes
from tests.demo_ids import ADMIN, SHARMA_OWNER


def test_uploads_get_the_bigger_body_limit():
    shop = uuid.uuid4()
    assert body_limit_for(f"/v1/shops/{shop}/stock-intake/bill-photo/image") == UPLOAD_BODY_MAX
    assert body_limit_for("/v1/inbound/whatsapp/bill") == UPLOAD_BODY_MAX
    assert body_limit_for(f"/v1/shops/{shop}/stock-intake/workbook") == UPLOAD_BODY_MAX
    assert body_limit_for(f"/v1/counter/{shop}/heard") < UPLOAD_BODY_MAX


async def test_a_body_over_the_limit_gets_413_before_it_is_read(client):
    r = await client.post("/v1/auth/otp/request", content=b"x" * (1024 * 1024 + 1),
                          headers={"Content-Type": "application/json"})
    assert r.status_code == 413 and r.json()["code"] == "payload_too_large"


async def test_the_gate_runs_two_at_once_then_answers_busy():
    gate = Gate(2, wait_s=0.05)
    release = asyncio.Event()

    async def slow() -> str:
        await release.wait()
        return "ok"

    first, second = asyncio.create_task(gate.run(slow)), asyncio.create_task(gate.run(slow))
    await asyncio.sleep(0)
    with pytest.raises(ApiError) as busy:
        await gate.run(slow)
    assert busy.value.problem.status == 503 and busy.value.problem.code == "busy"
    release.set()
    assert await first == await second == "ok"
    assert await gate.run(slow) == "ok"  # slots come back


def test_a_rate_limit_is_per_key_and_forgets_idle_keys():
    rl = RateLimit(2, 60.0, max_keys=2)
    rl.hit("a", now=0)
    rl.hit("a", now=1)
    with pytest.raises(ApiError) as e:
        rl.hit("a", now=2)
    assert e.value.problem.status == 429
    rl.hit("b", now=2)
    rl.hit("a", now=61)  # the window moved on
    rl.hit("c", now=62)
    assert set(rl._hits) == {"a", "c"}  # at most max_keys, the oldest went first


def test_ocr_refuses_a_giant_image_without_decoding_it():
    from PIL import Image

    buf = io.BytesIO()
    Image.new("L", (8001, 10)).save(buf, format="PNG")
    assert ocr_image_bytes(buf.getvalue()) == ""


def test_otp_maps_never_hold_more_than_the_cap(monkeypatch):
    monkeypatch.setattr(auth, "MAX_PHONES", 3)
    for n in range(6):
        auth._rate_limit(f"+91900000{n:04d}")
    assert len(auth._sent) == 3 and "+919000000005" in auth._sent


async def test_one_address_can_ask_for_a_few_dozen_codes_then_waits(client, monkeypatch):
    monkeypatch.setattr(auth, "_by_address", RateLimit(3, 600.0))
    codes = [(await client.post("/v1/auth/otp/request", json={"phone": f"+9198123000{n:02d}"})).status_code
             for n in range(4)]
    assert codes[:3] == [202, 202, 202] and codes[3] == 429


@pytest.mark.db
async def test_the_reset_secret_and_cooldown_are_off_unless_set(seeded, client, login, monkeypatch):
    s = get_settings()
    monkeypatch.setattr(s, "demo_reset_enabled", True)
    h = await login(ADMIN)

    async def reset(extra: dict | None = None) -> int:
        return (await client.post("/v1/demo/reset", headers={**h, **(extra or {}),
                                                             "Idempotency-Key": str(uuid.uuid4())})).status_code

    assert await reset() == 200
    monkeypatch.setattr(s, "demo_reset_secret", "team-only")
    assert await reset() == 403
    assert await reset({"X-Demo-Reset-Secret": "wrong"}) == 403
    assert await reset({"X-Demo-Reset-Secret": "team-only"}) == 200
    monkeypatch.setattr(s, "demo_reset_cooldown_s", 60)
    assert await reset({"X-Demo-Reset-Secret": "team-only"}) == 429


@pytest.mark.db
async def test_the_seeded_accounts_can_be_locked(seeded, client, login, monkeypatch):
    from app.seed.load import sid

    h = await login(ADMIN)
    owner = sid("user", "sharma")
    monkeypatch.setattr(get_settings(), "demo_lock_seeded_users", True)
    r = await client.patch(f"/v1/users/{owner}", headers=h, json={"disabled": True})
    assert r.status_code == 409 and r.json()["code"] == "seeded_user_locked"
    assert (await client.patch(f"/v1/users/{owner}", headers=h, json={"name": "Ravi S"})).status_code == 200
    assert (await login(SHARMA_OWNER))  # still signs in


def test_a_users_oldest_stream_ends_past_the_cap_and_new_ones_always_open():
    broker = LocalBroker()
    user = uuid.uuid4()
    subs = [broker.subscribe(["shop:x"], user_id=user) for _ in range(STREAMS_PER_USER + 1)]
    assert subs[0].closed.is_set() and subs[0].reason == "overflow"
    assert not any(s.closed.is_set() for s in subs[1:])
    other = broker.subscribe(["shop:x"], user_id=uuid.uuid4())
    assert not other.closed.is_set()
