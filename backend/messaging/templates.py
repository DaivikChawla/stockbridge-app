"""Owner message templates in English, Hindi and Punjabi (prompt 16).

`templates.json` holds every request and notification the agent sends an owner. Filling is safe by design:
- placeholders are `{name}` only, replaced in one regex pass (never `str.format`, so no attribute or index
  access, and a value holding `{qty}` is never expanded again);
- only the params a key lists are used; anything else in the dict is dropped before rendering;
- text values lose control, format (bidi, zero-width) and brace characters and are cut to 60 characters
  without leaving a dangling combining mark.

**Privacy rule:** a receiving shop's keys (`request.take.*`, `explain.why.take.*`) list no field that could
carry the giving shop's name, sales or stock. `tests/test_messaging.py` checks it.
"""
from __future__ import annotations

import json
import re
import unicodedata
from dataclasses import dataclass, field
from datetime import date
from functools import lru_cache
from pathlib import Path
from typing import Any

LOCALES = ("en", "hi", "pa")
PLACEHOLDER = re.compile(r"\{([a-z_]+)\}")
MAX_TEXT = 60

WEEKDAYS = {
    "en": ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"],
    "hi": ["सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार"],
    "pa": ["ਸੋਮਵਾਰ", "ਮੰਗਲਵਾਰ", "ਬੁੱਧਵਾਰ", "ਵੀਰਵਾਰ", "ਸ਼ੁੱਕਰਵਾਰ", "ਸ਼ਨੀਵਾਰ", "ਐਤਵਾਰ"],
}
MONTHS = {
    "en": ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"],
    "hi": ["जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर",
           "दिसंबर"],
    "pa": ["ਜਨਵਰੀ", "ਫ਼ਰਵਰੀ", "ਮਾਰਚ", "ਅਪ੍ਰੈਲ", "ਮਈ", "ਜੂਨ", "ਜੁਲਾਈ", "ਅਗਸਤ", "ਸਤੰਬਰ", "ਅਕਤੂਬਰ", "ਨਵੰਬਰ",
           "ਦਸੰਬਰ"],
}
# Keys a receiving shop reads. Their params must never name or describe the giving shop.
RECEIVER_PREFIXES = ("request.take.", "explain.why.take.")
# Fields that would describe another shop. No key may list them (the privacy test also checks this).
OTHER_SHOP_FIELDS = frozenset({"from_shop", "from_shop_id", "holder", "holder_name", "holder_sales", "to_shop",
                               "shop_name", "other_shop", "holder_weekly_sales", "holder_stock"})


@dataclass(frozen=True)
class Rendered:
    key: str
    locale: str
    text: str
    review: dict[str, str] = field(default_factory=dict)

    @property
    def needs_native_review(self) -> bool:
        return self.locale in self.review

    @property
    def needs_brand_review(self) -> bool:
        return "brand" in self.review


@lru_cache
def catalogue() -> dict[str, dict[str, Any]]:
    data = json.loads((Path(__file__).with_name("templates.json")).read_text(encoding="utf-8"))
    return data["keys"]


def keys() -> list[str]:
    return sorted(catalogue())


def clean_text(value: Any, limit: int = MAX_TEXT) -> str:
    """A product or batch name made safe to place in a message: one line, no braces, no control/format chars."""
    s = unicodedata.normalize("NFC", str(value))
    s = "".join(" " if ch in "\n\r\t" else ch for ch in s)
    s = "".join(ch for ch in s if unicodedata.category(ch)[0] != "C" and ch not in "{}<>")
    s = re.sub(r"\s+", " ", s).strip()
    if len(s) > limit:
        s = s[:limit]
        while s and unicodedata.category(s[-1]) in ("Mn", "Mc"):  # never end on a vowel sign or virama alone
            s = s[:-1]
        s = s.rstrip()
    return s


def rupees(paise: int) -> str:
    """₹1,23,456 (Indian grouping); paise only when not whole rupees."""
    paise = int(paise)
    sign = "-" if paise < 0 else ""
    r, p = divmod(abs(paise), 100)
    digits = str(r)
    if len(digits) > 3:
        head, tail = digits[:-3], digits[-3:]
        groups = []
        while len(head) > 2:
            groups.insert(0, head[-2:])
            head = head[:-2]
        if head:
            groups.insert(0, head)
        digits = ",".join(groups) + "," + tail
    return f"{sign}₹{digits}" + (f".{p:02d}" if p else "")


def day(d: date | str, locale: str, weekday: bool = False) -> str:
    if isinstance(d, str):
        d = date.fromisoformat(d[:10])
    out = f"{d.day} {MONTHS[locale][d.month - 1]}"
    return f"{WEEKDAYS[locale][d.weekday()]} {out}" if weekday else out


def _value(name: str, raw: Any, locale: str, item_names: dict[str, str] | None) -> str:
    if name.endswith("_paise"):
        return rupees(int(raw))
    if name.endswith("_on"):
        return day(raw, locale, weekday=name == "van_on")
    if name == "item":
        local = (item_names or {}).get(locale)
        return clean_text(local or raw)
    if isinstance(raw, bool):
        raise ValueError(f"{name}: not a number")
    if isinstance(raw, int):
        return str(raw)
    if isinstance(raw, float):
        return str(round(raw))
    return clean_text(raw)


def render(key: str, locale: str, params: dict[str, Any], *, item_names: dict[str, str] | None = None) -> Rendered:
    """Fill one template. Unknown key → KeyError; a listed param missing → KeyError; unknown locale → English."""
    entry = catalogue()[key]
    loc = locale if locale in LOCALES else "en"
    allowed = set(entry["params"])
    values = {n: _value(n, params[n], loc, item_names) for n in allowed}  # KeyError if one is missing
    text = PLACEHOLDER.sub(lambda m: values[m.group(1)], entry[loc])  # one pass: values are never re-read
    review = {k: v for k, v in entry.get("review", {}).items() if k in (loc, "brand")}
    return Rendered(key=key, locale=loc, text=text, review=review)


def local_item_names(local_names: dict[str, Any] | None) -> dict[str, str]:
    """The catalogue's `local_names` ({"hi": ["नमक"], ...}) → the first name per locale."""
    out = {}
    for loc, names in (local_names or {}).items():
        if isinstance(names, list) and names:
            out[loc] = str(names[0])
        elif isinstance(names, str) and names:
            out[loc] = names
    return out
