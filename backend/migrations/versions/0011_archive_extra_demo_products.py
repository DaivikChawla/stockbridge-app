"""Archive extra products in the synthetic demo distributor's catalogue.

Keep the product IDs and historical stock and sales intact when deploying over an old seed.
"""

import sqlalchemy as sa
from alembic import op

revision = "0011"
down_revision = "0010"
branch_labels = None
depends_on = None

DEMO_DISTRIBUTOR = "9314f6b8-10c9-5860-a259-c8f96000286c"
EXTRA_PRODUCTS = (
    "amul_butter_100", "amul_taaza_500", "md_dahi_400", "aashirvaad_atta_5kg",
    "fortune_soya_1l", "tata_sampann_toor_1kg", "india_gate_basmati_1kg", "madhur_sugar_1kg",
    "everest_garam_masala_100", "mdh_chana_masala_100", "tata_tea_premium_250", "frooti_10",
    "thums_up_250", "bisleri_1l", "haldiram_bhujia_200", "marie_gold_10", "hide_seek_30",
    "kitkat_10", "clinic_plus_2", "lifebuoy_10", "boroplus_40", "parachute_100",
    "vim_bar_10", "rin_bar_10", "harpic_500", "good_knight_refill",
)


def upgrade() -> None:
    catalogue = sa.table("catalogue_item", sa.column("distributor_id", sa.Uuid),
                         sa.column("id"), sa.column("active", sa.Boolean))
    distributor = sa.table("distributor", sa.column("id", sa.Uuid), sa.column("is_synthetic", sa.Boolean))
    demo = sa.select(distributor.c.id).where(distributor.c.id == DEMO_DISTRIBUTOR,
                                             distributor.c.is_synthetic).scalar_subquery()
    op.execute(catalogue.update().where(catalogue.c.distributor_id == demo,
                                        catalogue.c.id.in_(EXTRA_PRODUCTS)).values(active=False))


def downgrade() -> None:
    # Older app versions support inactive products. Reactivating rows could undo earlier owner decisions.
    pass
