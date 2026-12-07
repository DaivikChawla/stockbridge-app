"""Sign-in, tokens, and the rule that the database (not the token) decides role and scope."""
import uuid
from datetime import UTC, datetime, timedelta

import jwt
import pytest

from tests.demo_ids import ADMIN, BANSAL, BANSAL_OWNER, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db


async def test_otp_request_is_simulated_and_rate_limited(seeded, client):
    r = await client.post("/v1/auth/otp/request", json={"phone": "+919812300001"})
    assert r.status_code == 202 and r.json() == {"simulated": True, "label": "Simulated OTP"}
    for _ in range(4):
        await client.post("/v1/auth/otp/request", json={"phone": "+919812300001"})
    r = await client.post("/v1/auth/otp/request", json={"phone": "+919812300001"})
    assert r.status_code == 429 and r.json()["code"] == "too_many_requests"
    assert r.headers["content-type"].startswith("application/problem+json")


async def test_bad_phone_is_422(seeded, client):
    r = await client.post("/v1/auth/otp/request", json={"phone": "98123"})
    assert r.status_code == 422 and r.json()["code"] == "validation_error"


async def test_wrong_code_and_unknown_phone_look_the_same(seeded, client):
    a = await client.post("/v1/auth/otp/verify", json={"phone": SHARMA_OWNER, "code": "000000"})
    b = await client.post("/v1/auth/otp/verify", json={"phone": "+919999999999", "code": "123456"})
    assert a.status_code == b.status_code == 401
    assert a.json()["code"] == b.json()["code"] == "otp_invalid"


async def test_verify_returns_token_and_scope(seeded, client):
    r = await client.post("/v1/auth/otp/verify", json={"phone": SHARMA_OWNER, "code": "123456"})
    body = r.json()
    assert r.status_code == 200 and body["simulated_otp"] is True
    assert body["me"]["distributor"]["synthetic"] is True
    assert [s["id"] for s in body["me"]["shops"]] == [str(SHARMA)]
    claims = jwt.decode(body["token"], options={"verify_signature": False})
    assert set(claims) == {"sub", "distributor_id", "role", "sid", "iat", "exp"}  # sid: task 24


async def test_otp_outside_demo_mode_is_501(seeded, client, monkeypatch):
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "demo_mode", False)
    r = await client.post("/v1/auth/otp/verify", json={"phone": SHARMA_OWNER, "code": "123456"})
    assert r.status_code == 501 and r.json()["code"] == "otp_provider_missing"


async def test_missing_tampered_and_expired_tokens(seeded, client, login):
    assert (await client.get("/v1/me")).status_code == 401
    h = await login(SHARMA_OWNER)
    token = h["Authorization"].split()[1]
    assert (await client.get("/v1/me", headers={"Authorization": f"Bearer {token[:-3]}abc"})).status_code == 401
    claims = jwt.decode(token, options={"verify_signature": False})
    from app.config import get_settings
    expired = jwt.encode({**claims, "exp": int((datetime.now(UTC) - timedelta(minutes=1)).timestamp())},
                         get_settings().jwt_secret, algorithm="HS256")
    r = await client.get("/v1/me", headers={"Authorization": f"Bearer {expired}"})
    assert r.status_code == 401 and r.json()["code"] == "token_invalid"
    forged = jwt.encode({**claims, "role": "distributor_admin"}, "not-the-secret-" + "y" * 40, algorithm="HS256")
    assert (await client.get("/v1/me", headers={"Authorization": f"Bearer {forged}"})).status_code == 401


async def test_role_and_status_come_from_the_database(seeded, client, login):
    admin = await login(ADMIN)
    owner = await login(BANSAL_OWNER)
    users = (await client.get("/v1/users", headers=admin)).json()
    bansal = next(u for u in users if u["phone"] == BANSAL_OWNER)
    # Demote: the old token stops working at once (its role no longer matches).
    r = await client.patch(f"/v1/users/{bansal['id']}", headers=admin, json={"role": "helper"})
    assert r.status_code == 200
    r = await client.get("/v1/me", headers=owner)
    assert r.status_code == 401 and r.json()["code"] == "token_revoked"
    # Disable: sign-in and old tokens both stop.
    await client.patch(f"/v1/users/{bansal['id']}", headers=admin, json={"role": "shop_owner"})
    owner = await login(BANSAL_OWNER)
    await client.patch(f"/v1/users/{bansal['id']}", headers=admin, json={"disabled": True})
    assert (await client.get("/v1/me", headers=owner)).status_code == 401
    r = await client.post("/v1/auth/otp/verify", json={"phone": BANSAL_OWNER, "code": "123456"})
    assert r.status_code == 401


async def test_scope_change_applies_without_a_new_token(seeded, client, login):
    admin = await login(ADMIN)
    owner = await login(BANSAL_OWNER)
    assert (await client.get(f"/v1/shops/{BANSAL}/lots", headers=owner)).status_code == 200
    users = (await client.get("/v1/users", headers=admin)).json()
    bansal = next(u for u in users if u["phone"] == BANSAL_OWNER)
    await client.patch(f"/v1/users/{bansal['id']}", headers=admin, json={"shop_ids": [str(SHARMA)]})
    assert (await client.get(f"/v1/shops/{BANSAL}/lots", headers=owner)).status_code == 404
    assert (await client.get(f"/v1/shops/{SHARMA}/lots", headers=owner)).status_code == 200


async def test_token_for_a_deleted_user_is_rejected(seeded, client):
    from app.security import issue_token

    token, _ = issue_token(uuid.uuid4(), uuid.uuid4(), "distributor_admin")
    r = await client.get("/v1/me", headers={"Authorization": f"Bearer {token}"})
    assert r.status_code == 401


def test_two_sign_ins_in_the_same_second_get_different_tokens_and_ids():
    """Task 24 (ADR-035): every sign-in has its own id, so a phone can tell one login from the next even when the
    same user signs in twice within a second (the old token held only sub, distributor, role, iat and exp)."""
    from unittest.mock import patch

    from app.security import issue_token, read_token

    from datetime import UTC, datetime

    uid, did = uuid.uuid4(), uuid.uuid4()
    same_second = datetime.now(UTC).replace(microsecond=0)
    with patch("app.security.datetime") as clock:
        clock.now.return_value = same_second
        a, _ = issue_token(uid, did, "shop_owner")
        b, _ = issue_token(uid, did, "shop_owner")
    assert a != b
    assert read_token(a)["sid"] != read_token(b)["sid"]
    pinned, _ = issue_token(uid, did, "shop_owner", "abc123")
    assert read_token(pinned)["sid"] == "abc123"


async def test_sign_in_returns_its_own_session_id(seeded, client):
    from app.security import read_token

    first = (await client.post("/v1/auth/otp/verify", json={"phone": BANSAL_OWNER, "code": "123456"})).json()
    second = (await client.post("/v1/auth/otp/verify", json={"phone": BANSAL_OWNER, "code": "123456"})).json()
    assert first["session_id"] and first["session_id"] != second["session_id"]
    assert read_token(first["token"])["sid"] == first["session_id"]
