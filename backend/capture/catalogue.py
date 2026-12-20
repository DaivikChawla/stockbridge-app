"""The catalogue capture works against: item ids, prices, and every name people say for each item.

Two sources give the same shape:
- `SEED`: the 18-item fixed catalogue in `app/seed/catalogue.py`, prices in **rupees**. The capture evals use it,
  so their published numbers stay comparable.
- `from_rows()`: a distributor's `catalogue_item` rows, prices in **paise** (what the API uses).

The checksum only needs every price and the amount paid in the same unit.

Names come from `aliases` (romanised) and `local_names` (en/hi, including Devanagari), because
Sarvam's codemix mode writes Hindi words in Devanagari and English words in Latin script.
"""
from __future__ import annotations

import re
import unicodedata
from collections.abc import Iterable
from dataclasses import dataclass, field
from typing import Any

from app.seed.catalogue import ITEMS


@dataclass(frozen=True)
class CItem:
    id: str
    label: str
    price: int
    aliases: tuple[str, ...] = field(default_factory=tuple)


# Danda and double danda end a sentence; nukta and chandrabindu vary between speech engines and typists.
# An apostrophe joins its word ("Lay's" is "lays"), it does not split it.
_PUNCT = re.compile(r"[^\w\s₹ऀ-ॣ०-ॿ]")
_LENIENT = str.maketrans({"़": None, "ँ": "ं", "-": " ", "'": None, "’": None, "‘": None, "ʼ": None})


def tokens(text: str) -> list[str]:
    """Lower-case words, with Devanagari kept whole (vowel signs are not word breaks)."""
    text = unicodedata.normalize("NFC", text).lower().translate(_LENIENT)
    return _PUNCT.sub(" ", text).split()


def stem(token: str) -> str:
    """A word as an item name is matched: a plural "s" dropped ("Maggis", "Lay's" and "lay" all match "lays")."""
    return token[:-1] if len(token) > 3 and token.endswith("s") and not token.endswith("ss") else token


@dataclass
class Catalogue:
    items: list[CItem]
    in_paise: bool = False  # the seed catalogue is in rupees, the database in paise
    by_id: dict[str, CItem] = field(init=False)
    index: dict[str, frozenset[str]] = field(init=False)  # spoken phrase (normalised) -> ids it can mean
    max_len: int = field(init=False)
    # What the rule parser matches: each name with its words stemmed (`stem`), and a name of several words also
    # written as one ("parle g" -> "parleg", "good day" -> "goodday"), as speech engines write them either way.
    lookup: dict[str, frozenset[str]] = field(init=False)

    def __post_init__(self) -> None:
        self.by_id = {it.id: it for it in self.items}
        idx: dict[str, set[str]] = {}
        look: dict[str, set[str]] = {}
        for it in self.items:
            for a in it.aliases:
                words = tokens(a)
                if not words:
                    continue
                idx.setdefault(" ".join(words), set()).add(it.id)
                look.setdefault(" ".join(stem(w) for w in words), set()).add(it.id)
                if len(words) > 1:
                    look.setdefault(stem("".join(words)), set()).add(it.id)
        self.index = {k: frozenset(v) for k, v in idx.items()}
        self.lookup = {k: frozenset(v) for k, v in look.items()}
        self.max_len = max((len(k.split()) for k in self.lookup), default=1)

    def rupees(self, item_id: str) -> float:
        """The item's price in rupees, whatever unit the catalogue keeps."""
        price = self.by_id[item_id].price
        return price / 100 if self.in_paise else price

    def money(self, v: int) -> str:
        if not self.in_paise:
            return f"₹{v}"
        return f"₹{v // 100}" if v % 100 == 0 else f"₹{v / 100:.2f}"

    @property
    def ids(self) -> list[str]:
        return [it.id for it in self.items]


def _seed() -> Catalogue:
    return Catalogue([CItem(it.id, it.label, it.price, it.aliases) for it in ITEMS])


SEED = _seed()


def local_name_list(local_names: dict[str, Any] | None) -> list[str]:
    out: list[str] = []
    for names in (local_names or {}).values():
        if isinstance(names, str):
            out.append(names)
        elif isinstance(names, list):
            out.extend(n for n in names if isinstance(n, str))
    return out


def from_rows(rows: Iterable[Any]) -> Catalogue:
    """From `catalogue_item` rows (or anything with id, name, pack, mrp_paise, aliases, local_names, active)."""
    items = []
    for r in rows:
        if not getattr(r, "active", True):
            continue
        names = [*r.aliases, *local_name_list(r.local_names)]
        label_words = tokens(r.name)
        # Older or manually entered packs can be missing the generic spoken name.
        chips_pack = (label_words[:1] == ["lays"] or
                      (getattr(r, "category", None) == "snacks" and "chips" in label_words) or
                      any("chips" in tokens(name) or "चिप्स" in tokens(name) for name in names))
        if chips_pack:
            names.extend(("chips", "चिप्स"))
        names = list(dict.fromkeys(names))
        items.append(CItem(r.id, f"{r.name} {r.pack}", r.mrp_paise, tuple(names)))
    return Catalogue(items, in_paise=True)
