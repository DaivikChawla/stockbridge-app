"""Settings from the environment (and backend/.env). Secrets never have defaults."""
from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND = Path(__file__).resolve().parents[1]


def async_url(url: str) -> str:
    """Supabase hands out postgresql:// URLs; we always talk to Postgres through psycopg 3."""
    for prefix in ("postgresql+psycopg://", "postgresql://", "postgres://"):
        if url.startswith(prefix):
            return "postgresql+psycopg://" + url[len(prefix):]
    return url


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=BACKEND / ".env", extra="ignore")

    database_url: str = Field(default="", description="Supabase session pooler URL (see backend/.env.example)")
    jwt_secret: str = ""
    jwt_ttl_hours: int = 12
    # Demo mode: fixed OTP (shown as "Simulated OTP" in the apps) and POST /v1/demo/reset. Off unless set.
    demo_mode: bool = False
    demo_otp: str = "123456"
    db_pool_size: int = 5
    db_max_overflow: int = 2
    # FCM push (prompt 13): path to the Firebase service-account JSON, kept outside the repo. Unset → push off.
    fcm_credentials_file: str = ""
    # Retention (ADR-015): idempotency keys 7 days (the outbox can sit offline over a weekend), events 30 days.
    idempotency_ttl_hours: int = 168
    event_retention_days: int = 30

    @property
    def sqlalchemy_url(self) -> str:
        return async_url(self.database_url)

    def check(self) -> None:
        missing = [n for n, v in (("DATABASE_URL", self.database_url), ("JWT_SECRET", self.jwt_secret)) if not v]
        if missing:
            raise RuntimeError(f"Set {', '.join(missing)} in backend/.env (see backend/.env.example).")
        if len(self.jwt_secret) < 32:
            raise RuntimeError("JWT_SECRET must be at least 32 characters.")


@lru_cache
def get_settings() -> Settings:
    return Settings()
