"""Store shop-scoped WhatsApp stock-intake drafts, actions, and confirmation history (p90)."""

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision = "0016"
down_revision = "0015"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "whatsapp_activity",
        sa.Column("id", sa.Uuid(), primary_key=True),
        sa.Column("distributor_id", sa.Uuid(), sa.ForeignKey("distributor.id"), nullable=False),
        sa.Column("shop_id", sa.Uuid(), nullable=False),
        sa.Column("short_code", sa.String(length=16), nullable=False),
        sa.Column("message_id", sa.String(length=128), nullable=False),
        sa.Column("source", sa.String(length=24), nullable=False),
        sa.Column("status", sa.String(length=24), nullable=False),
        sa.Column("summary", sa.String(length=240), nullable=False),
        sa.Column("invoice_ref", sa.String(length=80), nullable=True),
        sa.Column("rows_json", postgresql.JSONB(astext_type=sa.Text()), nullable=False, server_default="[]"),
        sa.Column("missing_fields", postgresql.JSONB(astext_type=sa.Text()), nullable=False, server_default="[]"),
        sa.Column("receipt_ids", postgresql.JSONB(astext_type=sa.Text()), nullable=False, server_default="[]"),
        sa.Column("error_code", sa.String(length=64), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.UniqueConstraint("shop_id", "message_id", name="uq_whatsapp_activity_shop_message"),
        sa.UniqueConstraint("shop_id", "short_code", name="uq_whatsapp_activity_shop_code"),
        sa.ForeignKeyConstraint(["distributor_id", "shop_id"], ["shop.distributor_id", "shop.id"]),
        sa.CheckConstraint(
            "source IN ('text', 'bill_photo', 'command', 'help')",
            name="ck_whatsapp_activity_source_valid",
        ),
        sa.CheckConstraint(
            "status IN ('draft', 'awaiting_info', 'confirmed', 'edited', 'cancelled', 'failed')",
            name="ck_whatsapp_activity_status_valid",
        ),
    )
    op.create_index(op.f("ix_whatsapp_activity_distributor_id"), "whatsapp_activity", ["distributor_id"])
    op.create_index(op.f("ix_whatsapp_activity_shop_id"), "whatsapp_activity", ["shop_id"])
    op.create_index("ix_whatsapp_activity_shop_created", "whatsapp_activity", ["shop_id", "created_at"])
    op.execute("ALTER TABLE whatsapp_activity ENABLE ROW LEVEL SECURITY")
    op.execute("""
        DO $$
        DECLARE r text;
        BEGIN
          FOREACH r IN ARRAY ARRAY['anon', 'authenticated'] LOOP
            IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
              EXECUTE format('REVOKE ALL ON TABLE whatsapp_activity FROM %I', r);
            END IF;
          END LOOP;
        END $$;
    """)


def downgrade() -> None:
    op.drop_table("whatsapp_activity")
