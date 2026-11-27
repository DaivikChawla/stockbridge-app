"""Keyterms for Sarvam: up to 50 names the shop's customers actually say, so the recogniser favours them.

Order: the shop's best sellers first (sale lines of the last 28 days), then the rest of the catalogue. Terms are
taken round-robin (each item's first name, then each item's second name, …) so more items get a term.
Built once per shop per day (the catalogue and sales change slowly) and cached in memory.
"""
from __future__ import annotations

import uuid
from datetime import date, timedelta

from sqlalchemy import func
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.models.tables import CatalogueItem, Sale, SaleLine
from capture.catalogue import local_name_list

MAX_TERMS = 50
MAX_LEN = 64
_cache: dict[tuple[uuid.UUID, date], list[str]] = {}


def build(items: list[tuple[str, list[str]]]) -> list[str]:
    """`items`: (item id, its names in priority order), best seller first."""
    out: list[str] = []
    seen: set[str] = set()
    depth = max((len(n) for _, n in items), default=0)
    for k in range(depth):
        for _, names in items:
            if k < len(names):
                term = names[k].strip()
                key = term.casefold()
                if term and len(term) <= MAX_LEN and key not in seen:
                    seen.add(key)
                    out.append(term)
                    if len(out) == MAX_TERMS:
                        return out
    return out


async def for_shop(session: AsyncSession, distributor_id: uuid.UUID, shop_id: uuid.UUID, today: date) -> list[str]:
    hit = _cache.get((shop_id, today))
    if hit is not None:
        return hit
    rows = (await session.exec(select(CatalogueItem).where(CatalogueItem.distributor_id == distributor_id,
                                                           CatalogueItem.active))).all()
    since = today - timedelta(days=28)
    sold = dict((await session.exec(
        select(SaleLine.item_id, func.sum(SaleLine.qty)).join(Sale, Sale.id == SaleLine.sale_id)
        .where(SaleLine.shop_id == shop_id, Sale.client_created_at >= since)
        .group_by(SaleLine.item_id))).all())
    ranked = sorted(rows, key=lambda r: (-int(sold.get(r.id, 0) or 0), r.id))
    terms = build([(r.id, [r.name, *r.aliases, *local_name_list(r.local_names)]) for r in ranked])
    for key in [k for k in _cache if k[1] != today]:
        del _cache[key]
    _cache[(shop_id, today)] = terms
    return terms
