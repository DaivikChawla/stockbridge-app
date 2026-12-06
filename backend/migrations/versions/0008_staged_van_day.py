"""staged van day after a failed stop (task c3)

Additive: `move.pending_run_on`, the next van day a failed stop proposes for a move while both owners are asked
(AGENTS.md §5: the owner approves every route change). Null for every earlier move and once the owners answered.
The request kind check gains `reschedule`: the question "move it to the next van?" sent to each owner of the move.

Revision ID: 0008
Revises: 0007
Create Date: 2026-12-06 19:30:00
"""
from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = '0008'
down_revision: str | None = '0007'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column('move', sa.Column('pending_run_on', sa.Date(), nullable=True))
    op.drop_constraint(op.f('ck_request_kind_valid'), 'request', type_='check')
    op.create_check_constraint(op.f('ck_request_kind_valid'), 'request', "kind IN ('give', 'take', 'reschedule')")


def downgrade() -> None:
    # Reschedule questions have no place in the older schema: drop them (and anything pointing at them) first.
    op.execute("DELETE FROM shop_memory WHERE source_request_id IN (SELECT id FROM request WHERE kind = 'reschedule')")
    op.execute("DELETE FROM answer WHERE request_id IN (SELECT id FROM request WHERE kind = 'reschedule')")
    op.execute("DELETE FROM request WHERE kind = 'reschedule'")
    op.drop_constraint(op.f('ck_request_kind_valid'), 'request', type_='check')
    op.create_check_constraint(op.f('ck_request_kind_valid'), 'request', "kind IN ('give', 'take')")
    op.drop_column('move', 'pending_run_on')
