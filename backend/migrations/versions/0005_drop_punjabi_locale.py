"""drop the Punjabi locale (ADR-020)

Task c1. Not additive, unlike 0004: the locale CHECKs narrow from ('en', 'hi', 'pa') to ('en', 'hi').
Rows that still say 'pa' are moved first, so the new CHECKs hold and the API (whose Locale enum no longer has
'pa') can read every row back:
- app_user.locale and consent.locale: 'pa' becomes 'en' (English is the main language);
- shop.languages: 'pa' becomes 'en' in place ({pa,hi} -> {en,hi}), or is dropped if 'en' is already there;
  this is what the seed now writes for the same shops;
- catalogue_item.local_names: the 'pa' key is removed.

Downgrade widens the CHECKs again. The moved data is not restored (nothing says which rows were 'pa').

Revision ID: 0005
Revises: 0004
Create Date: 2026-12-05 09:00:00.000000
"""
from collections.abc import Sequence

from alembic import op

revision: str = '0005'
down_revision: str | None = '0004'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    # Mutable rows get a new version, so clients that cache by version see the change.
    bump = "version = version + 1, updated_at = now()"
    op.execute(f"UPDATE app_user SET locale = 'en', {bump} WHERE locale = 'pa'")
    op.execute("UPDATE consent SET locale = 'en' WHERE locale = 'pa'")
    op.execute(f"UPDATE shop SET languages = CASE WHEN 'en' = ANY(languages) THEN array_remove(languages, 'pa') "
               f"ELSE array_replace(languages, 'pa', 'en') END, {bump} WHERE 'pa' = ANY(languages)")
    op.execute(f"UPDATE catalogue_item SET local_names = local_names - 'pa', {bump} "
               "WHERE local_names -> 'pa' IS NOT NULL")
    for table in ('app_user', 'consent'):
        op.drop_constraint(op.f(f'ck_{table}_locale_valid'), table, type_='check')
        op.create_check_constraint(op.f(f'ck_{table}_locale_valid'), table, "locale IN ('en', 'hi')")


def downgrade() -> None:
    for table in ('app_user', 'consent'):
        op.drop_constraint(op.f(f'ck_{table}_locale_valid'), table, type_='check')
        op.create_check_constraint(op.f(f'ck_{table}_locale_valid'), table, "locale IN ('en', 'hi', 'pa')")
