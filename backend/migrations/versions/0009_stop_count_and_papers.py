"""stop count, owner confirmation and papers handed over (task 26)

Additive: `delivery.paper_ids`, the papers the driver handed over with this leg's count (empty for every earlier
row). Kept per leg, not per document, because a clearance bill goes to both ends of a move. The stop fail-reason check gains `owner_refused`: the owner said the count was not right, and the
failed-stop flow (task c3) asks both owners about the next van day.

`handover` is one count at one door waiting for its owner. Every answer names it (`delivery.submission_id`), and the
code's expiry and attempts live on it, so a restart resets nothing and an answer reaches only that count.

Revision ID: 0009
Revises: 0008
Create Date: 2026-12-07 12:00:00
"""
from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision: str = '0009'
down_revision: str | None = '0008'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column('delivery', sa.Column('paper_ids', postgresql.JSONB(astext_type=sa.Text()), nullable=False,
                                        server_default=sa.text("'[]'::jsonb")))
    op.drop_constraint(op.f('ck_stop_fail_reason_valid'), 'stop', type_='check')
    op.create_check_constraint(op.f('ck_stop_fail_reason_valid'), 'stop',
                               "fail_reason IS NULL OR fail_reason IN ('shop_closed', 'owner_absent', 'owner_refused', "
                               "'other')")
    op.create_table('handover',
    sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
    sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
    sa.Column('version', sa.Integer(), server_default='1', nullable=False),
    sa.Column('distributor_id', sa.Uuid(), nullable=False),
    sa.Column('id', sa.Uuid(), nullable=False),
    sa.Column('stop_id', sa.Uuid(), nullable=False),
    sa.Column('shop_id', sa.Uuid(), nullable=False),
    sa.Column('kind', sa.String(), nullable=False),
    sa.Column('run_on', sa.Date(), nullable=False),
    sa.Column('status', sa.String(), nullable=False),
    sa.Column('code_attempts', sa.Integer(), server_default='0', nullable=False),
    sa.Column('code_expires_at', sa.DateTime(timezone=True), nullable=False),
    sa.CheckConstraint("kind IN ('pick_up', 'drop')", name=op.f('ck_handover_kind_valid')),
    sa.CheckConstraint("status IN ('open', 'confirmed', 'refused', 'superseded')", name=op.f('ck_handover_status_valid')),
    sa.CheckConstraint('code_attempts >= 0', name=op.f('ck_handover_attempts_nonneg')),
    sa.ForeignKeyConstraint(['distributor_id', 'shop_id'], ['shop.distributor_id', 'shop.id'], name=op.f('fk_handover_distributor_id_shop_id_shop')),
    sa.ForeignKeyConstraint(['distributor_id', 'stop_id'], ['stop.distributor_id', 'stop.id'], name=op.f('fk_handover_distributor_id_stop_id_stop')),
    sa.ForeignKeyConstraint(['distributor_id'], ['distributor.id'], name=op.f('fk_handover_distributor_id_distributor')),
    sa.PrimaryKeyConstraint('id', name=op.f('pk_handover'))
    )
    op.create_index(op.f('ix_handover_distributor_id'), 'handover', ['distributor_id'], unique=False)
    op.create_index(op.f('ix_handover_shop_id_kind_run_on'), 'handover', ['shop_id', 'kind', 'run_on'], unique=False)
    op.add_column('delivery', sa.Column('submission_id', sa.Uuid(), nullable=True))
    op.create_index(op.f('ix_delivery_submission_id'), 'delivery', ['submission_id'], unique=False)
    op.create_foreign_key(op.f('fk_delivery_submission_id_handover'), 'delivery', 'handover', ['submission_id'], ['id'])
    op.execute('ALTER TABLE "handover" ENABLE ROW LEVEL SECURITY')
    op.execute(
        """
        DO $$
        DECLARE r text;
        BEGIN
          FOREACH r IN ARRAY ARRAY['anon', 'authenticated'] LOOP
            IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
              EXECUTE format('REVOKE ALL ON TABLE handover FROM %I', r);
            END IF;
          END LOOP;
        END $$;
        """
    )


def downgrade() -> None:
    op.drop_constraint(op.f('fk_delivery_submission_id_handover'), 'delivery', type_='foreignkey')
    op.drop_index(op.f('ix_delivery_submission_id'), table_name='delivery')
    op.drop_column('delivery', 'submission_id')
    op.drop_index(op.f('ix_handover_shop_id_kind_run_on'), table_name='handover')
    op.drop_index(op.f('ix_handover_distributor_id'), table_name='handover')
    op.drop_table('handover')
    # The older schema has no refused reason: keep those stops as "other".
    op.execute("UPDATE stop SET fail_reason = 'other' WHERE fail_reason = 'owner_refused'")
    op.drop_constraint(op.f('ck_stop_fail_reason_valid'), 'stop', type_='check')
    op.create_check_constraint(op.f('ck_stop_fail_reason_valid'), 'stop',
                               "fail_reason IS NULL OR fail_reason IN ('shop_closed', 'owner_absent', 'other')")
    op.drop_column('delivery', 'paper_ids')
