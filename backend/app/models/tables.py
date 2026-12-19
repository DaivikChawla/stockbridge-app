"""Database tables, one class per entity in docs/DATA_MODEL.md.

Tenancy rules built into the schema:
- every tenant table has distributor_id (indexed) and subclasses `Tenant`;
- parents expose UNIQUE (distributor_id, id) and children reference them with composite foreign keys,
  so a row can never point at another distributor's row;
- where a child must sit at the same shop as its parent (a sale line and its lot, a count and its lot,
  a move and its source lot), the shop id is part of the composite key too.
"""
from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Any

import sqlalchemy as sa
from sqlmodel import Field, SQLModel

from app.models import enums as E
from app.models.base import Mutable, Stamped, Tenant, jsonb, new_id, one_of, text_array, tfk, tz, utcnow

LAT_LNG = ("lat BETWEEN -90 AND 90", "lng BETWEEN -180 AND 180")


# ---------------------------------------------------------------- organisation


class Distributor(Mutable, table=True):
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    name: str
    city: str
    gstin: str | None = None
    policy: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    doc_seq: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    is_synthetic: bool = Field(default=False, sa_column_kwargs={"server_default": sa.false()})


class Route(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.CheckConstraint("depot_lat BETWEEN -90 AND 90", name="depot_lat_range"),
        sa.CheckConstraint("depot_lng BETWEEN -180 AND 180", name="depot_lng_range"),
        sa.CheckConstraint("event_seq >= 0", name="event_seq_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    name: str
    depot_lat: float
    depot_lng: float
    visit_days: list[int] = Field(default_factory=list, sa_type=sa.ARRAY(sa.Integer), nullable=False,
                                  sa_column_kwargs={"server_default": sa.text("'{}'::integer[]")})
    event_seq: int = Field(default=0, sa_type=sa.BigInteger, sa_column_kwargs={"server_default": "0"})
    twin_today: date | None = None  # demo only: pins "today" for the seed


class AppUser(Tenant, Mutable, table=True):
    __tablename__ = "app_user"
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.UniqueConstraint("phone"),  # one phone = one user, so OTP login is never ambiguous
        one_of("role", E.values(E.Role)),
        one_of("locale", E.values(E.Locale)),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    phone: str  # E.164
    name: str
    role: str
    helper_org: str | None = None  # set for JanAI Café helpers
    locale: str = "en"
    fcm_token: str | None = None  # unused: push tokens live in device_token (one user, many phones)
    disabled_at: datetime | None = Field(default=None, **tz(nullable=True))


class Shop(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "route_id"], "route"),
        tfk(["distributor_id", "assisted_by_user_id"], "app_user"),
        sa.Index(None, "distributor_id", "route_id"),
        sa.CheckConstraint(LAT_LNG[0], name="lat_range"),
        sa.CheckConstraint(LAT_LNG[1], name="lng_range"),
        sa.CheckConstraint("weekly_budget_paise >= 0 AND spent_this_week_paise >= 0", name="budget_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    route_id: uuid.UUID
    name: str
    shop_type: str
    address: str
    lat: float
    lng: float
    languages: list[str] = Field(default_factory=list, **text_array())
    weekly_budget_paise: int = 0
    spent_this_week_paise: int = 0
    onboarded_at: datetime | None = Field(default=None, **tz(nullable=True))
    assisted_by_user_id: uuid.UUID | None = None
    gstin: str | None = None  # most kiranas are unregistered: their clearance bill is a bill of supply


class UserScope(Tenant, Stamped, table=True):
    """Which shop or route a user can reach. Read on every request, never taken from the token."""

    __tablename__ = "user_scope"
    __table_args__ = (
        tfk(["distributor_id", "user_id"], "app_user"),
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "route_id"], "route"),
        sa.CheckConstraint("num_nonnulls(shop_id, route_id) = 1", name="one_target"),
        sa.Index("uq_user_scope_user_shop", "user_id", "shop_id", unique=True,
                 postgresql_where=sa.text("shop_id IS NOT NULL")),
        sa.Index("uq_user_scope_user_route", "user_id", "route_id", unique=True,
                 postgresql_where=sa.text("route_id IS NOT NULL")),
        sa.Index(None, "distributor_id", "user_id"),
        sa.Index(None, "shop_id"),
        sa.Index(None, "route_id"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    user_id: uuid.UUID
    shop_id: uuid.UUID | None = None
    route_id: uuid.UUID | None = None


class Consent(Tenant, Stamped, table=True):
    """One row per grant. Revoking sets revoked_at; a new grant is a new row."""

    __table_args__ = (
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "user_id"], "app_user"),
        tfk(["distributor_id", "assisted_by_user_id"], "app_user"),
        one_of("kind", E.values(E.ConsentKind)),
        one_of("locale", E.values(E.Locale)),
        sa.Index("uq_consent_live", "shop_id", "kind", unique=True, postgresql_where=sa.text("revoked_at IS NULL")),
        sa.CheckConstraint("revoked_at IS NULL OR revoked_at >= granted_at", name="revoked_after_granted"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    user_id: uuid.UUID  # who agreed (the owner)
    kind: str
    text_version: str
    locale: str
    granted_at: datetime = Field(default_factory=utcnow, **tz())
    revoked_at: datetime | None = Field(default=None, **tz(nullable=True))
    assisted_by_user_id: uuid.UUID | None = None


# ---------------------------------------------------------------- catalogue and stock


class CatalogueItem(Tenant, Mutable, table=True):
    __tablename__ = "catalogue_item"
    __table_args__ = (
        sa.CheckConstraint("mrp_paise >= 0 AND unit_cost_paise >= 0", name="money_nonneg"),
        sa.CheckConstraint("shelf_life_days > 0", name="shelf_life_pos"),
    )
    distributor_id: uuid.UUID = Field(foreign_key="distributor.id", primary_key=True)
    id: str = Field(primary_key=True)  # stable slug, e.g. surf_20
    name: str
    pack: str
    category: str
    mrp_paise: int
    unit_cost_paise: int
    shelf_life_days: int
    aliases: list[str] = Field(default_factory=list, **text_array())
    local_names: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    active: bool = Field(default=True, sa_column_kwargs={"server_default": sa.true()})


class Batch(Tenant, Stamped, table=True):
    """A manufacturer batch of one item. Its expiry is fixed once known: imports never overwrite it."""

    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.UniqueConstraint("distributor_id", "item_id", "batch_code"),
        tfk(["distributor_id", "item_id"], "catalogue_item"),
        sa.CheckConstraint("mfg_on IS NULL OR mfg_on <= expiry_on", name="mfg_before_expiry"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    item_id: str
    batch_code: str
    expiry_on: date
    mfg_on: date | None = None


class Lot(Tenant, Mutable, table=True):
    """A quantity of one batch at one shop. The twin's main input."""

    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.UniqueConstraint("distributor_id", "shop_id", "id"),
        sa.UniqueConstraint("distributor_id", "shop_id", "batch_id"),
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "batch_id"], "batch"),
        sa.Index(None, "batch_id"),
        one_of("source", E.values(E.LotSource)),
        sa.CheckConstraint("qty >= 0", name="qty_nonneg"),
        sa.CheckConstraint("reserved_qty >= 0 AND reserved_qty <= qty", name="reserved_within_qty"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    batch_id: uuid.UUID
    qty: int
    reserved_qty: int = Field(default=0, sa_column_kwargs={"server_default": "0"})
    source: str
    # Moves only when qty changes (not reserved_qty), so an offline count isn't flagged by a reservation.
    stock_changed_at: datetime = Field(default_factory=utcnow, **tz(now=True))


class StockReceipt(Tenant, Stamped, table=True):
    """One owner's confirmed addition to a lot. The purchase price belongs to this receipt."""

    __tablename__ = "stock_receipt"
    __table_args__ = (
        sa.UniqueConstraint("shop_id", "client_key"),
        tfk(["distributor_id", "shop_id", "lot_id"], "lot", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "received_by_user_id"], "app_user"),
        sa.CheckConstraint("qty > 0 AND mrp_paise >= 0 AND purchase_cost_paise >= 0", name="values_valid"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    lot_id: uuid.UUID
    received_by_user_id: uuid.UUID
    client_key: uuid.UUID
    client_hash: str
    qty: int
    mrp_paise: int
    purchase_cost_paise: int


class WhatsappActivity(Tenant, table=True):
    """Shop-scoped log of WhatsApp stock-intake drafts, edits, confirmations, and cancellations (p90)."""

    __tablename__ = "whatsapp_activity"
    __table_args__ = (
        sa.UniqueConstraint("shop_id", "message_id", name="uq_whatsapp_activity_shop_message"),
        sa.UniqueConstraint("shop_id", "short_code", name="uq_whatsapp_activity_shop_code"),
        tfk(["distributor_id", "shop_id"], "shop"),
        sa.Index("ix_whatsapp_activity_shop_created", "shop_id", "created_at"),
        sa.CheckConstraint(
            "source IN ('text', 'bill_photo', 'command', 'help')",
            name="source_valid",
        ),
        sa.CheckConstraint(
            "status IN ('draft', 'awaiting_info', 'confirmed', 'edited', 'cancelled', 'failed')",
            name="status_valid",
        ),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID = Field(index=True)
    short_code: str = Field(max_length=16)
    message_id: str = Field(max_length=128)
    source: str = Field(max_length=24)
    status: str = Field(max_length=24)
    summary: str = Field(max_length=240)
    invoice_ref: str | None = Field(default=None, max_length=80)
    rows_json: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    missing_fields: list[str] = Field(default_factory=list, **jsonb(server_default="[]"))
    receipt_ids: list[str] = Field(default_factory=list, **jsonb(server_default="[]"))
    error_code: str | None = Field(default=None, max_length=64)
    created_at: datetime = Field(default_factory=utcnow, **tz(now=True))
    updated_at: datetime = Field(default_factory=utcnow, **tz(now=True))


class StockCount(Tenant, Stamped, table=True):
    __tablename__ = "stock_count"
    __table_args__ = (
        tfk(["distributor_id", "shop_id", "lot_id"], "lot", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "counted_by_user_id"], "app_user"),
        sa.Index(None, "shop_id", "observed_at"),
        sa.Index(None, "lot_id"),
        one_of("status", E.values(E.StockCountStatus)),
        sa.CheckConstraint("counted_qty >= 0 AND system_qty >= 0", name="qty_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    lot_id: uuid.UUID
    counted_qty: int
    system_qty: int
    observed_at: datetime = Field(**tz())
    status: str
    counted_by_user_id: uuid.UUID


# ---------------------------------------------------------------- sales


class Sale(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.UniqueConstraint("distributor_id", "shop_id", "id"),
        sa.UniqueConstraint("shop_id", "idempotency_key"),
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "created_by_user_id"], "app_user"),
        sa.Index(None, "distributor_id", "shop_id", "client_created_at"),
        one_of("mode", E.values(E.SaleMode)),
        one_of("status", E.values(E.SaleStatus)),
        one_of("payment_source", E.values(E.PaymentSource)),
        one_of("parser", E.values(E.Parser)),
        one_of("checksum_result", E.values(E.ChecksumResult)),
        sa.CheckConstraint("total_paise >= 0 AND (paid_paise IS NULL OR paid_paise >= 0)", name="money_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    mode: str
    status: str
    paid_paise: int | None = None
    total_paise: int
    payment_source: str
    parser: str
    checksum_result: str
    question: dict[str, Any] | None = Field(default=None, **jsonb(nullable=True))
    client_created_at: datetime = Field(**tz())
    idempotency_key: uuid.UUID
    created_by_user_id: uuid.UUID
    taps: int = Field(default=0, sa_column_kwargs={"server_default": "0"})  # one-tap answers this bill needed
    settled_at: datetime | None = Field(default=None, **tz(nullable=True))  # first saved or cash-confirmed


class SaleEdit(Tenant, table=True):
    """One change to a bill after it was made (task 21): who, when, and the lines before it. Shop data, like
    sale_line: only the shop's owner and counter helpers read it. The audit_event row for it holds totals only."""

    __tablename__ = "sale_edit"
    __table_args__ = (
        tfk(["distributor_id", "shop_id", "sale_id"], "sale", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "editor_user_id"], "app_user"),
        sa.Index(None, "sale_id", "at"),
        sa.CheckConstraint("before_total_paise >= 0 AND after_total_paise >= 0", name="money_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    sale_id: uuid.UUID
    shop_id: uuid.UUID
    editor_user_id: uuid.UUID
    editor_role: str
    at: datetime = Field(default_factory=utcnow, **tz(now=True))
    before: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    before_total_paise: int
    before_status: str
    after_total_paise: int
    after_status: str


class SaleLine(Tenant, table=True):
    __tablename__ = "sale_line"
    __table_args__ = (
        tfk(["distributor_id", "shop_id", "sale_id"], "sale", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "shop_id", "lot_id"], "lot", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "item_id"], "catalogue_item"),
        sa.Index(None, "sale_id"),
        sa.Index(None, "distributor_id", "item_id"),
        sa.CheckConstraint("qty > 0", name="qty_pos"),
        sa.CheckConstraint("unit_price_paise >= 0", name="price_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    sale_id: uuid.UUID
    shop_id: uuid.UUID
    item_id: str
    qty: int
    unit_price_paise: int
    heard: str | None = Field(default=None, max_length=60)  # matched words only, never the utterance
    lot_id: uuid.UUID | None = None


class PaymentEvent(Tenant, Stamped, table=True):
    __tablename__ = "payment_event"
    __table_args__ = (
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "shop_id", "sale_id"], "sale", ["distributor_id", "shop_id", "id"]),
        sa.UniqueConstraint("shop_id", "notification_hash"),
        one_of("upi_app", E.values(E.UpiApp)),
        sa.CheckConstraint("amount_paise > 0", name="amount_pos"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    amount_paise: int
    upi_app: str
    posted_at: datetime = Field(**tz())
    notification_hash: str
    sale_id: uuid.UUID | None = None


class CounterSession(Tenant, Mutable, table=True):
    """Auto mode at one shop's counter (prompt 14): a grouping of heard lines. At most one open per shop.
    Never holds audio or transcripts; its lines keep only the matched words."""

    __tablename__ = "counter_session"
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "shop_id", "id"),
        tfk(["distributor_id", "shop_id"], "shop"),
        one_of("status", E.values(E.CounterStatus)),
        sa.Index("uq_counter_session_open", "shop_id", unique=True, postgresql_where=sa.text("status = 'open'")),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    status: str = "open"
    opened_at: datetime = Field(default_factory=utcnow, **tz())
    last_heard_at: datetime = Field(default_factory=utcnow, **tz())
    closed_at: datetime | None = Field(default=None, **tz(nullable=True))
    cleared_utterance_ids: list[str] = Field(default_factory=list, **text_array())


class CounterLine(Tenant, Stamped, table=True):
    """One heard item (qty + candidate packs). A payment consumes lines; `sale_id` says which bill took it.
    `heard_at` is the server's clock, so payments and lines are compared on one clock."""

    __tablename__ = "counter_line"
    __table_args__ = (
        tfk(["distributor_id", "shop_id", "session_id"], "counter_session", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "shop_id", "sale_id"], "sale", ["distributor_id", "shop_id", "id"]),
        sa.Index(None, "shop_id", "heard_at"),
        sa.UniqueConstraint("shop_id", "utterance_id", "position"),
        one_of("parser", E.values(E.Parser)),
        sa.CheckConstraint("qty BETWEEN 1 AND 50", name="qty_range"),
        sa.CheckConstraint("cardinality(candidates) >= 1", name="has_candidates"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    session_id: uuid.UUID
    utterance_id: str = Field(max_length=64)
    position: int = 0  # index of the line within its utterance
    qty: int
    candidates: list[str] = Field(default_factory=list, **text_array())
    heard: str | None = Field(default=None, max_length=60)  # matched words only, never the utterance
    parser: str
    heard_at: datetime = Field(default_factory=utcnow, **tz())
    sale_id: uuid.UUID | None = None


class KhataEntry(Tenant, Stamped, table=True):
    """Deferred (PRD COULD). Visible only to the shop's own users."""

    __tablename__ = "khata_entry"
    __table_args__ = (
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "shop_id", "sale_id"], "sale", ["distributor_id", "shop_id", "id"]),
        sa.Index(None, "shop_id", "noted_at"),
        tfk(["distributor_id", "created_by_user_id"], "app_user"),
        one_of("source", E.KHATA_SOURCE),
        sa.UniqueConstraint("shop_id", "client_key"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    # The app's Idempotency-Key for this entry and its body digest (task 24): a replay after the 7-day idempotency
    # record expired still finds this row. Null for entries made before, and for those a bill made.
    client_key: uuid.UUID | None = None
    client_hash: str | None = None
    customer_label: str
    amount_paise: int  # positive = given on credit, negative = paid back
    sale_id: uuid.UUID | None = None
    noted_at: datetime = Field(**tz())
    source: str = Field(default="tap", sa_column_kwargs={"server_default": "tap"})
    created_by_user_id: uuid.UUID | None = None


class ReorderSuggestion(Tenant, Mutable, table=True):
    """Deferred (PRD journey j)."""

    __tablename__ = "reorder_suggestion"
    __table_args__ = (
        tfk(["distributor_id", "shop_id"], "shop"),
        sa.Index(None, "shop_id", "for_on"),
        one_of("status", E.REORDER_STATUS),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    for_on: date
    lines: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    budget_left_paise: int
    status: str


# ---------------------------------------------------------------- agent


class AgentCycle(Tenant, Mutable, table=True):
    __tablename__ = "agent_cycle"
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "route_id"], "route"),
        sa.Index("uq_agent_cycle_open_per_route", "route_id", unique=True,
                 postgresql_where=sa.text("status NOT IN ('done', 'failed')")),
        sa.Index(None, "route_id", "status"),
        one_of("status", E.CYCLE_STATUS),
        one_of("trigger", E.CYCLE_TRIGGER),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    route_id: uuid.UUID
    status: str
    lease_until: datetime | None = Field(default=None, **tz(nullable=True))
    trigger: str
    at_risk: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    value_at_risk_paise: int = 0
    trace: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    started_at: datetime | None = Field(default=None, **tz(nullable=True))
    finished_at: datetime | None = Field(default=None, **tz(nullable=True))


class Proposal(Tenant, Stamped, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "cycle_id"], "agent_cycle"),
        sa.UniqueConstraint("cycle_id", "round"),
        one_of("solver", E.SOLVER),
        one_of("status", E.PROPOSAL_STATUS),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    cycle_id: uuid.UUID
    round: int
    solver: str
    solve_ms: int
    status: str


class Move(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "proposal_id"], "proposal"),
        # The source lot must sit at the giving shop.
        tfk(["distributor_id", "from_shop_id", "lot_id"], "lot", ["distributor_id", "shop_id", "id"]),
        tfk(["distributor_id", "to_shop_id"], "shop"),
        tfk(["distributor_id", "item_id"], "catalogue_item"),
        sa.Index(None, "proposal_id"),
        sa.Index(None, "lot_id", "status"),
        one_of("mode", E.MOVE_MODE),
        one_of("status", E.MOVE_STATUS),
        sa.CheckConstraint("from_shop_id <> to_shop_id", name="different_shops"),
        sa.CheckConstraint("planned_qty > 0 AND approved_qty >= 0", name="qty_valid"),
        sa.CheckConstraint("(picked_qty IS NULL OR picked_qty >= 0) AND (delivered_qty IS NULL OR delivered_qty >= 0)",
                           name="counts_nonneg"),
        sa.CheckConstraint("unit_price_paise >= 0", name="price_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    proposal_id: uuid.UUID
    lot_id: uuid.UUID
    from_shop_id: uuid.UUID
    to_shop_id: uuid.UUID
    item_id: str
    mode: str
    planned_qty: int
    approved_qty: int = 0
    picked_qty: int | None = None
    delivered_qty: int | None = None
    unit_price_paise: int
    status: str
    run_on: date | None = None  # the van day this move rides on; moves to the next visit day if a stop fails
    # The next van day a failed stop proposes, while both owners are asked (task c3). `run_on` changes only after
    # both say yes; a No or no answer clears this and the move keeps its day.
    pending_run_on: date | None = None


class Request(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "proposal_id"], "proposal"),
        tfk(["distributor_id", "move_id"], "move"),
        tfk(["distributor_id", "lot_id"], "lot"),
        tfk(["distributor_id", "shop_id"], "shop"),
        sa.Index(None, "shop_id", "status", "expires_at"),
        sa.Index(None, "proposal_id", "lot_id"),
        one_of("kind", E.REQUEST_KIND),
        one_of("status", E.REQUEST_STATUS),
        one_of("cancel_reason", E.CANCEL_REASON, nullable=True),
        sa.CheckConstraint("qty > 0 AND unit_price_paise >= 0", name="qty_price_valid"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    proposal_id: uuid.UUID
    move_id: uuid.UUID | None = None
    lot_id: uuid.UUID
    shop_id: uuid.UUID  # who is asked
    kind: str
    qty: int
    unit_price_paise: int
    message_key: str
    message_params: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    lot_version: int
    expires_at: datetime = Field(**tz())
    status: str
    cancel_reason: str | None = None
    reminded_at: datetime | None = Field(default=None, **tz(nullable=True))
    whatsapp_at: datetime | None = Field(default=None, **tz(nullable=True))  # simulated fallback sent


class Answer(Tenant, Stamped, table=True):
    __table_args__ = (
        tfk(["distributor_id", "request_id"], "request"),
        tfk(["distributor_id", "user_id"], "app_user"),
        sa.UniqueConstraint("request_id"),
        sa.CheckConstraint("accepted_qty >= 0", name="accepted_nonneg"),
        one_of("channel", E.ANSWER_CHANNEL),
        one_of("reason", E.DECLINE_REASON, nullable=True),
        sa.CheckConstraint("reason IS NULL OR accepted_qty = 0", name="reason_only_on_decline"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    request_id: uuid.UUID
    user_id: uuid.UUID
    accepted_qty: int
    answered_at: datetime = Field(**tz())
    idempotency_key: uuid.UUID
    channel: str = Field(default="app", sa_column_kwargs={"server_default": "app"})
    reason: str | None = Field(default=None, description="Why the owner said no (optional): " + ", ".join(E.DECLINE_REASON))


class Document(Tenant, Mutable, table=True):
    """Drafts only; an accountant posts them."""

    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "number"),
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "counterparty_shop_id"], "shop"),
        tfk(["distributor_id", "move_id"], "move"),
        tfk(["distributor_id", "lot_id"], "lot"),
        sa.Index(None, "shop_id"),
        sa.Index(None, "move_id"),
        one_of("type", E.DOCUMENT_TYPE),
        one_of("status", E.DOCUMENT_STATUS),
        tfk(["distributor_id", "approved_by_user_id"], "app_user"),
        sa.CheckConstraint("amount_paise >= 0", name="amount_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    type: str
    number: str
    shop_id: uuid.UUID
    counterparty_shop_id: uuid.UUID | None = None
    move_id: uuid.UUID | None = None
    lot_id: uuid.UUID
    lines: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))
    amount_paise: int
    status: str
    label: str = "Draft for the accountant"
    approved_by_user_id: uuid.UUID | None = None  # the accountant who approved the (simulated) export
    approved_at: datetime | None = Field(default=None, **tz(nullable=True))


class ShopMemory(Tenant, Mutable, table=True):
    """What the agent remembers about one shop across cycles (prompt 15): declines and caps with an expiry, typical
    answer time, preferred contact channel. Only the agent, the office and that shop's own users read it."""

    __tablename__ = "shop_memory"
    __table_args__ = (
        tfk(["distributor_id", "shop_id"], "shop"),
        tfk(["distributor_id", "source_request_id"], "request"),
        sa.Index(None, "shop_id", "kind"),
        sa.Index("uq_shop_memory_kind_item", "shop_id", "kind", sa.text("coalesce(item_id, '')"), unique=True),
        one_of("kind", E.MEMORY_KIND),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    shop_id: uuid.UUID
    kind: str
    item_id: str | None = None
    value: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    note: str  # plain English for the trace, e.g. "said no to Bournvita 500 g on 3 Dec"
    expires_at: datetime | None = Field(default=None, **tz(nullable=True))
    source_request_id: uuid.UUID | None = None


# ---------------------------------------------------------------- delivery


class RoutePlan(Tenant, Stamped, table=True):
    __tablename__ = "route_plan"
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        sa.UniqueConstraint("route_id", "run_on", "version"),
        tfk(["distributor_id", "route_id"], "route"),
        tfk(["distributor_id", "driver_user_id"], "app_user"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    route_id: uuid.UUID
    run_on: date
    version: int
    driver_user_id: uuid.UUID


class Stop(Tenant, Mutable, table=True):
    __table_args__ = (
        sa.UniqueConstraint("distributor_id", "id"),
        tfk(["distributor_id", "route_plan_id"], "route_plan"),
        tfk(["distributor_id", "shop_id"], "shop"),
        sa.Index(None, "route_plan_id", "seq"),
        one_of("action", E.STOP_ACTION),
        one_of("status", E.STOP_STATUS),
        one_of("fail_reason", E.STOP_FAIL_REASON, nullable=True),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    route_plan_id: uuid.UUID
    seq: int
    shop_id: uuid.UUID
    action: str
    items: list[dict[str, Any]] = Field(default_factory=list, **jsonb(server_default="[]"))  # no prices
    status: str
    changed_in_version: int | None = None
    fail_reason: str | None = None


class Delivery(Tenant, Mutable, table=True):
    __table_args__ = (
        tfk(["distributor_id", "stop_id"], "stop"),
        tfk(["distributor_id", "move_id"], "move"),
        tfk(["distributor_id", "owner_user_id"], "app_user"),
        sa.Index(None, "stop_id"),
        sa.Index(None, "move_id"),
        one_of("kind", E.STOP_ACTION),
        one_of("status", E.DELIVERY_STATUS),
        sa.CheckConstraint("expected_qty >= 0 AND counted_qty >= 0", name="qty_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    stop_id: uuid.UUID
    move_id: uuid.UUID
    kind: str
    expected_qty: int
    counted_qty: int
    route_plan_version: int
    status: str
    owner_user_id: uuid.UUID | None = None
    confirmed_at: datetime | None = Field(default=None, **tz(nullable=True))
    idempotency_key: uuid.UUID
    # The papers handed over with this leg (task 26): per leg, since a clearance bill goes to both ends of a move.
    paper_ids: list[str] = Field(default_factory=list, **jsonb(server_default="[]"))
    # The count this row belongs to (task 26): every answer names it, so a tap or a code reaches only that count.
    submission_id: uuid.UUID | None = Field(default=None, foreign_key="handover.id", index=True)


class Handover(Tenant, Mutable, table=True):
    """One count at one door, waiting for its owner (task 26). The owner's tap and the driver's code both name it;
    the code's attempts and expiry live here, so a restart never resets them, and the answer consumes it."""

    __table_args__ = (
        tfk(["distributor_id", "stop_id"], "stop"),
        tfk(["distributor_id", "shop_id"], "shop"),
        sa.Index(None, "shop_id", "kind", "run_on"),
        one_of("kind", E.STOP_ACTION),
        one_of("status", E.HANDOVER_STATUS),
        sa.CheckConstraint("code_attempts >= 0", name="attempts_nonneg"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    stop_id: uuid.UUID
    shop_id: uuid.UUID
    kind: str
    run_on: date
    status: str = "open"
    code_attempts: int = Field(default=0, sa_column_kwargs={"server_default": "0"})
    code_expires_at: datetime = Field(**tz())


# ---------------------------------------------------------------- system


class AuditEvent(Tenant, table=True):
    """Who did what, for money, legal and personal-data steps. No sale lines, no transcripts."""

    __tablename__ = "audit_event"
    __table_args__ = (
        tfk(["distributor_id", "actor_user_id"], "app_user"),
        sa.Index(None, "distributor_id", "at"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    actor_user_id: uuid.UUID | None = None  # null = the agent or the system
    action: str
    entity: str
    entity_id: str
    at: datetime = Field(default_factory=utcnow, **tz(now=True))
    detail: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))


class Event(Tenant, table=True):
    """Transactional outbox and live-update log, written in the same transaction as the change."""

    __table_args__ = (
        tfk(["distributor_id", "route_id"], "route"),
        sa.UniqueConstraint("route_id", "seq"),
        sa.Index(None, "occurred_at"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    route_id: uuid.UUID
    seq: int = Field(sa_type=sa.BigInteger)
    type: str  # validated in code; prompt 13 settles the final list
    entity: str
    entity_id: str
    entity_version: int | None = None
    audiences: list[str] = Field(default_factory=list, **text_array())
    payload: dict[str, Any] = Field(default_factory=dict, **jsonb(server_default="{}"))
    actor_user_id: uuid.UUID | None = None
    correlation_id: uuid.UUID | None = None
    occurred_at: datetime = Field(default_factory=utcnow, **tz(now=True))


class IdempotencyRecord(Tenant, table=True):
    __tablename__ = "idempotency_record"
    __table_args__ = (
        tfk(["distributor_id", "actor_user_id"], "app_user"),
        sa.UniqueConstraint("actor_user_id", "endpoint", "key"),
        sa.Index(None, "created_at"),
        one_of("status", E.IDEMPOTENCY_STATUS),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    actor_user_id: uuid.UUID
    endpoint: str  # method + concrete path, e.g. "POST /v1/stock-counts"
    key: uuid.UUID
    body_hash: str
    status: str
    response_status: int | None = None
    response_body: dict[str, Any] | None = Field(default=None, **jsonb(nullable=True))
    created_at: datetime = Field(default_factory=utcnow, **tz(now=True))


class DeviceToken(Tenant, table=True):
    """An FCM registration token for a signed-in app (prompt 13). One phone can be signed in for two shops (the
    demo's phone 2), so the same token may belong to two users; unique per (user, token)."""

    __tablename__ = "device_token"
    __table_args__ = (
        tfk(["distributor_id", "user_id"], "app_user"),
        sa.UniqueConstraint("user_id", "token"),
        one_of("app", E.DEVICE_APPS),
        one_of("platform", E.DEVICE_PLATFORMS),
        sa.CheckConstraint("length(token) BETWEEN 20 AND 4096", name="token_length"),
    )
    id: uuid.UUID = Field(default_factory=new_id, primary_key=True)
    user_id: uuid.UUID
    token: str
    app: str
    platform: str = "android"
    created_at: datetime = Field(default_factory=utcnow, **tz(now=True))
    last_seen_at: datetime = Field(default_factory=utcnow, **tz(now=True))


TENANT_MODELS: list[type[SQLModel]] = [
    Route, AppUser, Shop, UserScope, Consent, CatalogueItem, Batch, Lot, StockCount, Sale, SaleLine,
    SaleEdit, PaymentEvent, CounterSession, CounterLine, KhataEntry, ReorderSuggestion, AgentCycle, Proposal, Move, Request, Answer, Document,
    RoutePlan, Stop, Delivery, ShopMemory, AuditEvent, Event, IdempotencyRecord, DeviceToken, WhatsappActivity,
]
