"""Signed session tokens. The token holds only sub, distributor_id and role (ARCHITECTURE §9)."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta

import jwt

from app.config import get_settings

ALGORITHM = "HS256"


def issue_token(user_id: uuid.UUID, distributor_id: uuid.UUID, role: str) -> tuple[str, datetime]:
    s = get_settings()
    now = datetime.now(UTC)
    exp = now + timedelta(hours=s.jwt_ttl_hours)
    claims = {"sub": str(user_id), "distributor_id": str(distributor_id), "role": role,
              "iat": int(now.timestamp()), "exp": int(exp.timestamp())}
    return jwt.encode(claims, s.jwt_secret, algorithm=ALGORITHM), exp


def read_token(token: str) -> dict:
    """Raises jwt.PyJWTError when the token is bad or expired."""
    return jwt.decode(token, get_settings().jwt_secret, algorithms=[ALGORITHM],
                      options={"require": ["sub", "distributor_id", "role", "exp"]})
