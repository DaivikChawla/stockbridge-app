"""The migration, the schema's tenant guarantees and the Supabase lock-down."""
import uuid

import pytest
from sqlalchemy import create_engine, text
from sqlalchemy.exc import IntegrityError

from app.config import async_url

pytestmark = pytest.mark.db


def test_upgrade_check_downgrade_upgrade(migrated):
    from alembic import command

    from tests.conftest import TEST_URL, alembic_config

    cfg = alembic_config()
    command.check(cfg)  # models and migration agree
    command.downgrade(cfg, "base")
    eng = create_engine(async_url(TEST_URL))
    with eng.connect() as c:
        left = c.execute(text("SELECT count(*) FROM pg_tables WHERE schemaname='public' "
                              "AND tablename <> 'alembic_version'")).scalar()
    assert left == 0
    command.upgrade(cfg, "head")
    command.check(cfg)
    eng.dispose()


def _sync_engine():
    from tests.conftest import TEST_URL
    return create_engine(async_url(TEST_URL))


def test_rls_on_every_table(migrated):
    eng = _sync_engine()
    with eng.connect() as c:
        rows = c.execute(text("SELECT tablename, rowsecurity FROM pg_tables WHERE schemaname='public'")).all()
    eng.dispose()
    assert len(rows) == 32  # 27 in 0001 + device_token (0002) + counter_session, counter_line (0003) + shop_memory (0004)
    # + alembic_version
    assert all(r.rowsecurity for r in rows), [r.tablename for r in rows if not r.rowsecurity]


async def test_composite_keys_block_cross_tenant_rows(seeded):
    """A lot can't point at another distributor's shop, even with a correct-looking shop id."""
    eng = _sync_engine()
    other = uuid.uuid4()
    from tests.demo_ids import SHARMA

    with eng.begin() as c:
        c.execute(text("INSERT INTO distributor (id, name, city) VALUES (:d, 'Other', 'Ludhiana')"), {"d": other})
    with pytest.raises(IntegrityError), eng.begin() as c:
        batch = uuid.uuid4()
        c.execute(text("INSERT INTO catalogue_item (distributor_id, id, name, pack, category, mrp_paise, "
                       "unit_cost_paise, shelf_life_days) VALUES (:d, 'x_1', 'X', '1', 'c', 100, 80, 10)"), {"d": other})
        c.execute(text("INSERT INTO batch (id, distributor_id, item_id, batch_code, expiry_on) "
                       "VALUES (:b, :d, 'x_1', 'B1', '2027-01-01')"), {"b": batch, "d": other})
        c.execute(text("INSERT INTO lot (id, distributor_id, shop_id, batch_id, qty, source) "
                       "VALUES (:l, :d, :s, :b, 1, 'opening')"), {"l": uuid.uuid4(), "d": other, "s": SHARMA, "b": batch})
    eng.dispose()


async def test_scope_row_needs_exactly_one_target(seeded):
    from app.seed.load import sid
    from tests.demo_ids import DISTRIBUTOR_ID, ROUTE_ID, SHARMA

    eng = _sync_engine()
    with pytest.raises(IntegrityError), eng.begin() as c:
        c.execute(text("INSERT INTO user_scope (id, distributor_id, user_id, shop_id, route_id) "
                       "VALUES (:i, :d, :u, :s, :r)"),
                  {"i": uuid.uuid4(), "d": DISTRIBUTOR_ID, "u": sid("user", "driver"), "s": SHARMA, "r": ROUTE_ID})
    with pytest.raises(IntegrityError), eng.begin() as c:  # duplicate assignment (NULLs must not dodge the unique)
        c.execute(text("INSERT INTO user_scope (id, distributor_id, user_id, route_id) VALUES (:i, :d, :u, :r)"),
                  {"i": uuid.uuid4(), "d": DISTRIBUTOR_ID, "u": sid("user", "driver"), "r": ROUTE_ID})
    eng.dispose()


async def test_one_live_consent_per_kind(seeded):
    from app.seed.load import sid
    from tests.demo_ids import DISTRIBUTOR_ID, SHARMA

    eng = _sync_engine()
    with pytest.raises(IntegrityError), eng.begin() as c:
        c.execute(text("INSERT INTO consent (id, distributor_id, shop_id, user_id, kind, text_version, locale, "
                       "granted_at) VALUES (:i, :d, :s, :u, 'microphone', 'mic-v1', 'pa', now())"),
                  {"i": uuid.uuid4(), "d": DISTRIBUTOR_ID, "s": SHARMA, "u": sid("user", "sharma")})
    eng.dispose()
