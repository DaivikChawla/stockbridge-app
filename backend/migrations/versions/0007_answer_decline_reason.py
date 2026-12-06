"""answer decline reason (task 22)

Additive: `answer.reason`, the owner's optional reason for a No from the shop app's chips (no space, doesn't sell
here, price too high, have enough). Null for every earlier answer and for any yes.

Revision ID: 0007
Revises: 0006
Create Date: 2026-12-06 16:30:00
"""
from collections.abc import Sequence

import sqlalchemy as sa
import sqlmodel
from alembic import op

revision: str = '0007'
down_revision: str | None = '0006'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column('answer', sa.Column('reason', sqlmodel.sql.sqltypes.AutoString(), nullable=True))
    op.create_check_constraint(
        op.f('ck_answer_reason_valid'), 'answer',
        "reason IS NULL OR reason IN ('no_space', 'not_selling', 'price', 'have_enough')")
    op.create_check_constraint(op.f('ck_answer_reason_only_on_decline'), 'answer',
                               'reason IS NULL OR accepted_qty = 0')


def downgrade() -> None:
    op.drop_constraint(op.f('ck_answer_reason_only_on_decline'), 'answer', type_='check')
    op.drop_constraint(op.f('ck_answer_reason_valid'), 'answer', type_='check')
    op.drop_column('answer', 'reason')
