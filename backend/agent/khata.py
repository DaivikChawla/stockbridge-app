"""Parse a spoken khata (udhaar book) line: "Sharma ji 120 udhaar" → (Sharma ji, +₹120).

Rule-based, no model: the owner says a name, an amount and whether it was given on credit or paid back. In
English, Hinglish or Hindi script. Returns None when the name or the amount is missing, so the app
asks again instead of guessing.
"""
from __future__ import annotations

import re
from dataclasses import dataclass

from capture.capture import NUMBER_WORDS

TENS = {"bees": 20, "tees": 30, "chalis": 40, "pachas": 50, "pachaas": 50, "saath": 60, "sattar": 70,
        "assi": 80, "nabbe": 90, "बीस": 20, "तीस": 30, "चालीस": 40, "पचास": 50, "साठ": 60, "सत्तर": 70, "अस्सी": 80,
        "नब्बे": 90}
HUNDRED = {"sau", "so", "सौ", "hundred"}
THOUSAND = {"hazaar", "hazar", "हज़ार", "हजार", "thousand"}
FRACTION = {"dedh": 1.5, "डेढ़": 1.5, "dhai": 2.5, "ढाई": 2.5}
PAID = {"diye", "diya", "de", "jama", "wapas", "lautaye", "paid", "returned", "दिए", "दिये", "जमा", "वापस",
        "लौटाए"}
CREDIT = {"udhaar", "udhar", "udhaari", "baaki", "baki", "likh", "likho", "credit", "उधार", "बाकी", "लिखो"}
FILLER = {"ne", "ka", "ki", "ke", "ko", "rupaye", "rupees", "rs", "rs.", "₹", "rupay", "रुपये", "रुपए",
          "mein", "में", "do", "दो", "hai", "है"}
_AMOUNT_TOKEN = re.compile(r"₹?(\d+|\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})+,\d{3})")


@dataclass(frozen=True)
class KhataLine:
    customer_label: str
    amount_rupees: int  # positive = given on credit, negative = paid back


def _amount(tokens: list[str]) -> tuple[int | None, set[int]]:
    """The amount and the token positions it used. Digits win; else number words with sau/hazaar."""
    for i, t in enumerate(tokens):
        m = _AMOUNT_TOKEN.fullmatch(t)
        if m:
            digits = m.group(1).replace(",", "")
            return (int(digits), {i}) if len(digits) <= 6 else (None, set())
        if re.fullmatch(r"₹?\d[\d,.]*", t):
            return None, set()  # invalid grouping or a fractional amount in a whole-rupee draft
    total, cur, used = 0.0, 0.0, set()
    for i, t in enumerate(tokens):
        if t in FRACTION:
            cur += FRACTION[t]
        elif t in TENS:
            cur += TENS[t]
        elif t in NUMBER_WORDS and t not in ("do",):  # "do" is also "give"; handled below
            cur += NUMBER_WORDS[t]
        elif t == "do" and i + 1 < len(tokens) and tokens[i + 1] in HUNDRED | THOUSAND:
            cur += 2
        elif t in HUNDRED:
            total += (cur or 1) * 100
            cur = 0
        elif t in THOUSAND:
            total += (cur or 1) * 1000
            cur = 0
        else:
            continue
        used.add(i)
    total += cur
    return (int(total), used) if used and total > 0 else (None, set())


# Scripts the parser has no words for (Gurmukhi, since ADR-020). A line in one of them could carry a "paid back"
# word it can't see, so it is asked again instead of being saved as new credit.
_UNREAD_SCRIPT = re.compile(r"[\u0A00-\u0A7F]")


def parse(text: str) -> KhataLine | None:
    if _UNREAD_SCRIPT.search(text):
        return None
    line = re.sub(r"(?<=\d)[ \t]*,[ \t]*(?=\d)", ",", text.strip().lower())
    tokens = [t for t in re.split(r"\s+|(?<!\d),|,(?!\d)", line) if t]
    amount, used = _amount(tokens)
    if amount is None:
        return None
    paid = any(t in PAID for t in tokens) and not any(t in CREDIT for t in tokens)
    name_tokens = []
    for i, t in enumerate(tokens):
        if i in used:
            break
        if t in FILLER or t in PAID or t in CREDIT:
            continue
        name_tokens.append(t)
    if not name_tokens:
        return None
    label = " ".join(w if not w.isascii() else w.capitalize() if w != "ji" else "ji" for w in name_tokens)
    return KhataLine(label[:60], -amount if paid else amount)
