"""Store owner-confirmed stock receipts and their shop-only purchase prices."""

import sqlalchemy as sa
from alembic import op

revision = "0014"
down_revision = "0012"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "stock_receipt",
        sa.Column("id", sa.Uuid(), primary_key=True),
        sa.Column("distributor_id", sa.Uuid(), sa.ForeignKey("distributor.id"), nullable=False),
        sa.Column("shop_id", sa.Uuid(), nullable=False),
        sa.Column("lot_id", sa.Uuid(), nullable=False),
        sa.Column("received_by_user_id", sa.Uuid(), nullable=False),
        sa.Column("client_key", sa.Uuid(), nullable=False),
        sa.Column("client_hash", sa.String(), nullable=False),
        sa.Column("qty", sa.Integer(), nullable=False),
        sa.Column("mrp_paise", sa.Integer(), nullable=False),
        sa.Column("purchase_cost_paise", sa.Integer(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.UniqueConstraint("shop_id", "client_key"),
        sa.ForeignKeyConstraint(["distributor_id", "shop_id", "lot_id"],
                                ["lot.distributor_id", "lot.shop_id", "lot.id"]),
        sa.ForeignKeyConstraint(["distributor_id", "received_by_user_id"], ["app_user.distributor_id", "app_user.id"]),
        sa.CheckConstraint("qty > 0 AND mrp_paise >= 0 AND purchase_cost_paise >= 0", name="values_valid"),
    )
    op.create_index(op.f("ix_stock_receipt_distributor_id"), "stock_receipt", ["distributor_id"])
    op.execute("ALTER TABLE stock_receipt ENABLE ROW LEVEL SECURITY")
    op.execute("""
        DO $$
        DECLARE r text;
        BEGIN
          FOREACH r IN ARRAY ARRAY['anon', 'authenticated'] LOOP
            IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
              EXECUTE format('REVOKE ALL ON TABLE stock_receipt FROM %I', r);
            END IF;
          END LOOP;
        END $$;
    """)


def downgrade() -> None:
    op.drop_table("stock_receipt")
