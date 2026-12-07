"""Signed session tokens. The token holds only sub, distributor_id, role and `sid` (ARCHITECTURE §9).

`sid` is a random id per sign-in (task 24, ADR-035): two sign-ins of the same user in the same second used to mint the
same token, so a phone could not tell one login from the next. It is not stored on the server and names no one."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta

import jwt

from app.config import get_settings

ALGORITHM = "HS256"


def issue_token(user_id: uuid.UUID, distributor_id: uuid.UUID, role: str,
                session_id: str | None = None) -> tuple[str, datetime]:
    s = get_settings()
    now = datetime.now(UTC)
    exp = now + timedelta(hours=s.jwt_ttl_hours)
    claims = {"sub": str(user_id), "distributor_id": str(distributor_id), "role": role,
              "sid": session_id or new_session_id(), "iat": int(now.timestamp()), "exp": int(exp.timestamp())}
    return jwt.encode(claims, s.jwt_secret, algorithm=ALGORITHM), exp


def new_session_id() -> str:
    """A fresh login id: 128 random bits, unique per sign-in."""
    return uuid.uuid4().hex


def read_token(token: str) -> dict:
    """Raises jwt.PyJWTError when the token is bad or expired."""
    return jwt.decode(token, get_settings().jwt_secret, algorithms=[ALGORITHM],
                      options={"require": ["sub", "distributor_id", "role", "exp"]})
