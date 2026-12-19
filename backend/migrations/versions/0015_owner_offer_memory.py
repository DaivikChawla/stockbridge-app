"""Owner offers (p68): a shop owner can ask the agent to move a lot to another shop. Stored as shop memory."""

from alembic import op

revision = "0015"
down_revision = "0014"
branch_labels = None
depends_on = None

CONSTRAINT = "ck_shop_memory_kind_valid"


def upgrade() -> None:
    op.drop_constraint(op.f(CONSTRAINT), "shop_memory", type_="check")
    op.create_check_constraint(op.f(CONSTRAINT), "shop_memory",
                               "kind IN ('decline', 'cap', 'answer_time', 'channel', 'offer')")


def downgrade() -> None:
    op.execute("DELETE FROM shop_memory WHERE kind = 'offer'")
    op.drop_constraint(op.f(CONSTRAINT), "shop_memory", type_="check")
    op.create_check_constraint(op.f(CONSTRAINT), "shop_memory", "kind IN ('decline', 'cap', 'answer_time', 'channel')")
