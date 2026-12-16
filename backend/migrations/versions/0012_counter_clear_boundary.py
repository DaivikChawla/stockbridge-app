"""Record clear-bill boundaries so older in-flight transcripts cannot restore the lines."""

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision = "0012"
down_revision = "0011"
branch_labels = None
depends_on = None

CONSTRAINT = "ck_counter_session_status_valid"


def upgrade() -> None:
    op.add_column("counter_session", sa.Column("cleared_utterance_ids", postgresql.ARRAY(sa.Text()),
                                              nullable=False, server_default=sa.text("'{}'::text[]")))
    op.drop_constraint(op.f(CONSTRAINT), "counter_session", type_="check")
    op.create_check_constraint(op.f(CONSTRAINT), "counter_session",
                               "status IN ('open', 'closed', 'expired', 'cleared')")


def downgrade() -> None:
    op.execute("UPDATE counter_session SET status = 'expired' WHERE status = 'cleared'")
    op.drop_constraint(op.f(CONSTRAINT), "counter_session", type_="check")
    op.create_check_constraint(op.f(CONSTRAINT), "counter_session", "status IN ('open', 'closed', 'expired')")
    op.drop_column("counter_session", "cleared_utterance_ids")
