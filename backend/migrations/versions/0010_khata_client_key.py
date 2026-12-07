"""khata entry keeps the app's mutation id (task 24)

Additive: `khata_entry.client_key` (the app's Idempotency-Key) and `client_hash` (its body digest), both nullable,
unique per shop. A khata write replayed after the 7-day idempotency record expired returns the same entry instead of
adding a second one; the same key with a different body is refused. Older rows and bill-made rows keep nulls
(Postgres lets nulls repeat under a unique constraint).

Revision ID: 0010
Revises: 0009
Create Date: 2026-12-07 15:00:00
"""
from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = '0010'
down_revision: str | None = '0009'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column('khata_entry', sa.Column('client_key', sa.Uuid(), nullable=True))
    op.add_column('khata_entry', sa.Column('client_hash', sa.String(), nullable=True))
    op.create_unique_constraint('uq_khata_entry_shop_id_client_key', 'khata_entry', ['shop_id', 'client_key'])


def downgrade() -> None:
    op.drop_constraint('uq_khata_entry_shop_id_client_key', 'khata_entry', type_='unique')
    op.drop_column('khata_entry', 'client_hash')
    op.drop_column('khata_entry', 'client_key')
