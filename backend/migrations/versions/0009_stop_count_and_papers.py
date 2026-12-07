"""stop count, owner confirmation and papers handed over (task 26)

Additive: `delivery.paper_ids`, the papers the driver handed over with this leg's count (empty for every earlier
row). Kept per leg, not per document, because a clearance bill goes to both ends of a move. The stop fail-reason check gains `owner_refused`: the owner said the count was not right, and the
failed-stop flow (task c3) asks both owners about the next van day.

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


def downgrade() -> None:
    # The older schema has no refused reason: keep those stops as "other".
    op.execute("UPDATE stop SET fail_reason = 'other' WHERE fail_reason = 'owner_refused'")
    op.drop_constraint(op.f('ck_stop_fail_reason_valid'), 'stop', type_='check')
    op.create_check_constraint(op.f('ck_stop_fail_reason_valid'), 'stop',
                               "fail_reason IS NULL OR fail_reason IN ('shop_closed', 'owner_absent', 'other')")
    op.drop_column('delivery', 'paper_ids')
