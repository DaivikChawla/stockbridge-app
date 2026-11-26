"""Shared pieces for the database models: ids, timestamps, enum checks and the tenant base."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime

import sqlalchemy as sa
from sqlmodel import Field, SQLModel
from uuid6 import uuid7

# Stable constraint names, so Alembic migrations stay reviewable and reversible.
SQLModel.metadata.naming_convention = {
    "ix": "ix_%(table_name)s_%(column_0_N_name)s",
    "uq": "uq_%(table_name)s_%(column_0_N_name)s",
    "ck": "ck_%(table_name)s_%(constraint_name)s",
    "fk": "fk_%(table_name)s_%(column_0_N_name)s_%(referred_table_name)s",
    "pk": "pk_%(table_name)s",
}


def new_id() -> uuid.UUID:
    """UUIDv7: sortable by creation time, so ids also work as cursors."""
    return uuid.UUID(int=uuid7().int)


def utcnow() -> datetime:
    return datetime.now(UTC)


def tz(nullable: bool = False, now: bool = False) -> dict:
    """Keyword args for a timestamptz column."""
    kw: dict = {"sa_type": sa.DateTime(timezone=True), "nullable": nullable}
    if now:
        kw["sa_column_kwargs"] = {"server_default": sa.func.now()}
    return kw


def jsonb(nullable: bool = False, server_default: str | None = None) -> dict:
    from sqlalchemy.dialects.postgresql import JSONB
    kw: dict = {"sa_type": JSONB, "nullable": nullable}
    if server_default is not None:
        kw["sa_column_kwargs"] = {"server_default": sa.text(f"'{server_default}'::jsonb")}
    return kw


def text_array() -> dict:
    from sqlalchemy.dialects.postgresql import ARRAY
    return {"sa_type": ARRAY(sa.Text), "nullable": False,
            "sa_column_kwargs": {"server_default": sa.text("'{}'::text[]")}}


def one_of(column: str, values: list[str] | tuple[str, ...], nullable: bool = False) -> sa.CheckConstraint:
    """A text column restricted to a fixed set of values (cheaper to extend than a Postgres ENUM)."""
    vals = ", ".join(f"'{v}'" for v in values)
    cond = f"{column} IN ({vals})"
    if nullable:
        cond = f"{column} IS NULL OR {cond}"
    return sa.CheckConstraint(cond, name=f"{column}_valid")


def tfk(cols: list[str], table: str, ref_cols: list[str] | None = None) -> sa.ForeignKeyConstraint:
    """Composite foreign key that carries distributor_id, so a row can never point across tenants."""
    ref_cols = ref_cols or ["distributor_id", "id"]
    return sa.ForeignKeyConstraint(cols, [f"{table}.{c}" for c in ref_cols])


class Tenant(SQLModel):
    """Base for every table that belongs to one distributor. The request tenant guard filters on it."""

    distributor_id: uuid.UUID = Field(foreign_key="distributor.id", index=True)


class Stamped(SQLModel):
    created_at: datetime = Field(default_factory=utcnow, **tz(now=True))


class Mutable(Stamped):
    updated_at: datetime = Field(default_factory=utcnow, **tz(now=True))
    version: int = Field(default=1, sa_column_kwargs={"server_default": "1"})
