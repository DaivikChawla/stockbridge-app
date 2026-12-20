"""Parse an owner's spoken inventory note into editable stock-intake draft rows.

Pure, deterministic, and side-effect free: never writes stock, never calls the live Counter/UPI flow,
never infers an expiry date from typical shelf life, and never guesses units per case.
Audio is never stored; transcripts are never logged.
"""
from __future__ import annotations

import calendar
import re
from dataclasses import dataclass, field
from datetime import date
from decimal import Decimal, InvalidOperation

from capture.capture import NUMBER_WORDS
from capture.catalogue import Catalogue, stem, tokens

MAX_ROWS = 20
MAX_TEXT_LEN = 1200
MAX_QTY = 100_000
MAX_MONEY_PAISE = 2_000_000_000
MAX_BATCH_LEN = 40

# Extra inventory counts beyond the counter's 1–20 spoken list (Hindi, Devanagari, English).
_EXTRA_NUMBERS: dict[str, int] = {
    "dozen": 12, "darjan": 12, "दर्जन": 12,
    "pacchis": 25, "pachis": 25, "पच्चीस": 25,
    "chaubis": 24, "chobis": 24, "चौबीस": 24,
    "tees": 30, "tis": 30, "thirty": 30, "तीस": 30,
    "chalis": 40, "chaalis": 40, "forty": 40, "चालीस": 40,
    "pachas": 50, "pachaas": 50, "fifty": 50, "पचास": 50,
    "saath": 60, "sixty": 60, "साठ": 60,
    "sattar": 70, "seventy": 70, "सत्तर": 70,
    "assi": 80, "eighty": 80, "अस्सी": 80,
    "nabbe": 90, "ninety": 90, "नब्बे": 90,
    "sau": 100, "hundred": 100, "सौ": 100,
    "pandrah": 15, "pandra": 15, "barah": 12, "baarah": 12,
}
INVENTORY_NUMBERS: dict[str, int] = {**NUMBER_WORDS, **_EXTRA_NUMBERS}

CASE_WORDS = frozenset({
    "case", "cases", "carton", "cartons", "peti", "petis", "petiyan",
    "पेटी", "पेटियां", "पेटियाँ", "कार्टन", "बॉक्स", "box", "boxes",
})
PACK_WORDS = frozenset({
    "pack", "packs", "packet", "packets", "pkt", "pkts", "piece", "pieces", "pc", "pcs",
    "unit", "units", "bottle", "bottles", "jar", "jars", "pouch", "pouches", "bar", "bars",
    "bag", "bags", "patti", "पैक", "पैकेट", "पीस", "बोतल", "जार", "पाउच", "डब्बा", "डिब्बा",
})

_MONTHS: dict[str, int] = {
    "jan": 1, "january": 1, "जनवरी": 1,
    "feb": 2, "february": 2, "फरवरी": 2, "फ़रवरी": 2,
    "mar": 3, "march": 3, "मार्च": 3,
    "apr": 4, "april": 4, "अप्रैल": 4,
    "may": 5, "मई": 5,
    "jun": 6, "june": 6, "जून": 6,
    "jul": 7, "july": 7, "जुलाई": 7,
    "aug": 8, "august": 8, "अगस्त": 8,
    "sep": 9, "sept": 9, "september": 9, "सितंबर": 9, "सितम्बर": 9,
    "oct": 10, "october": 10, "अक्टूबर": 10,
    "nov": 11, "november": 11, "नवंबर": 11, "नवम्बर": 11,
    "dec": 12, "december": 12, "दिसंबर": 12, "दिसम्बर": 12,
}
_MONTH_ALT = "|".join(sorted(_MONTHS, key=len, reverse=True))

# Split clauses only on explicit item separators (never on dots inside decimals or dates, nor commas in "June 30, 2027").
_CLAUSE_SPLIT = re.compile(
    r"(?:,(?!\s*\d{4}\b)|[;।|\n]+|\s+(?:and|aur|plus|phir|then|और|फिर|प्लस)\s+)",
    re.IGNORECASE,
)

# Structured field extractors (matched and stripped before catalogue alias matching so numbers aren't double-read).
_ISO_EXPIRY = re.compile(
    r"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{4}-\d{2}-\d{2})",
    re.IGNORECASE,
)
_BARE_ISO = re.compile(r"\b(\d{4}-\d{2}-\d{2})\b")
_DMY_EXPIRY = re.compile(
    r"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{1,2})[/\-](\d{1,2})[/\-](\d{2,4})",
    re.IGNORECASE,
)
_TEXT_DMY_EXPIRY = re.compile(
    rf"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)?\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{{1,2}})(?:st|nd|rd|th)?[\s\-]+({_MONTH_ALT})[a-z]*[\s,\-/]+(\d{{2,4}})\b",
    re.IGNORECASE,
)
_TEXT_DMY_COMPACT_EXPIRY = re.compile(
    rf"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)?\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{{1,2}})({_MONTH_ALT})[a-z]*[\s,\-/]+(\d{{2,4}})\b",
    re.IGNORECASE,
)
_TEXT_MDY_EXPIRY = re.compile(
    rf"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)?\s*(?:date|on|तारीख)?\s*[:\-]?\s*({_MONTH_ALT})[a-z]*\s+(\d{{1,2}})(?:st|nd|rd|th)?[\s,\-/]+(\d{{2,4}})\b",
    re.IGNORECASE,
)
_SPACED_DMY_EXPIRY = re.compile(
    r"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{1,2})\s+(\d{1,2})\s+(\d{2,4})\b",
    re.IGNORECASE,
)
_MY_EXPIRY = re.compile(
    r"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)\s*(?:date|on|तारीख)?\s*[:\-]?\s*(\d{1,2})[/\-](\d{4})",
    re.IGNORECASE,
)
_TEXT_MY_EXPIRY = re.compile(
    rf"(?:exp(?:iry|ires?)?|एक्सपायरी|एक्सपायर)\s*(?:date|on|तारीख)?\s*[:\-]?\s*({_MONTH_ALT})\s+(\d{{4}})",
    re.IGNORECASE,
)
_BATCH_STOP = r"(?=\s+(?:mrp|printed|cost|purchase|buying|buy|rate|price|khar[ie]d|exp(?:iry|ires?)?|qty|quantity|packs?|packets?|cases?|rupees?|rs\.?|₹|at|for|एमआरपी|खरीद|एक्सपायरी|रेट)\b|[,;।\n]|\s*$)"
_BATCH = re.compile(
    r"(?:(?:batch|badge|patch)(?:\s*(?:code|no\.?|number|#))?|lot(?:\s*(?:code|no\.?|number|#))?|बैच(?:\s*कोड)?|लॉट)\s*[:\-]?\s*"
    rf"([A-Za-z0-9][A-Za-z0-9\-/]{{0,39}}(?:\s+[A-Za-z0-9]{{1,6}}){{0,3}}){_BATCH_STOP}",
    re.IGNORECASE,
)
_MRP = re.compile(
    r"(?:mrp|printed\s*mrp|print(?:\s*rate)?|एमआरपी|प्रिंट(?:\s*रेट)?)\s*[:\-]?\s*(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)\s*(?:rs\.?|rupees?|rupaye|रुपये|/-)?",
    re.IGNORECASE,
)
_COST = re.compile(
    r"(?:purchase\s*cost|buying\s*cost|buy(?:\s*price|\s*rate)?|bought\s*(?:at|for)|cost(?:\s*price)?|rate|khar[ie]d(?:\s*rate|\s*daam|\s*cost)?|price|खरीद(?:\s*रेट|\s*दाम)?|लागत|रेट)\s*[:\-]?\s*(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)\s*(?:rs\.?|rupees?|rupaye|रुपये|/-)?",
    re.IGNORECASE,
)
_INFORMAL_COST = re.compile(
    r"(?:\b(?:at|for)\s+(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)\s*(?:rs\.?|rupees?|rupaye|रुपये|/-)?(?:\s*(?:each|per\s*pack))?\b"
    r"|\b(\d+(?:\.\d{1,2})?)\s*(?:rs\.?|rupees?|rupaye|रुपये|/-)\s*(?:each|per\s*pack|mein|me|में)\b)",
    re.IGNORECASE,
)
# Explicit case × units-per-case: "2 cases of 24", "2 peti 12 piece", "2 case x 24", "24 per case"
_CASES_OF = re.compile(
    r"\b(\d{1,4})\s*(?:cases?|cartons?|petis?|petiyan|box(?:es)?|पेटी|कार्टन|बॉक्स)\s*(?:of|x|×|me|mein|में|@)?\s*(\d{1,4})\s*(?:packs?|packets?|pieces?|pcs?|units?|पैक|पीस)?\b",
    re.IGNORECASE,
)
_PER_CASE = re.compile(
    r"\b(\d{1,4})\s*(?:packs?|packets?|pieces?|pcs?|units?|पैक|पीस)?\s*(?:per|/)\s*(?:case|carton|peti|box|पेटी)\b",
    re.IGNORECASE,
)
_DOZEN_NUMBER_WORDS = "|".join(
    re.escape(word).replace("ं", "[ंँ]") for word in INVENTORY_NUMBERS
    if not word.isdecimal() and word not in {"dozen", "darjan", "दर्जन"}
)
_DOZEN_BEFORE = re.compile(
    rf"(?<![\w.])(?:(?P<number>[+-]?\d*\.?\d+)|(?P<word>{_DOZEN_NUMBER_WORDS}))"
    r"\s+(?:dozen|darjan|दर्जन)\b",
    re.IGNORECASE,
)


@dataclass
class VoiceStockRow:
    """One editable draft row extracted from a spoken clause."""
    item_id: str | None = None
    candidates: list[str] = field(default_factory=list)
    qty: int | None = None
    cases: int | None = None
    units_per_case: int | None = None
    unit_kind: str = "packs"  # "packs" | "cases"
    mrp_paise: int | None = None
    purchase_cost_paise: int | None = None
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None
    missing_fields: list[str] = field(default_factory=list)
    uncertain_fields: list[str] = field(default_factory=list)
    spoken_label: str = ""


def _rupees_to_paise(raw: str) -> int | None:
    try:
        paise = int((Decimal(raw) * 100).to_integral_value())
    except (InvalidOperation, ValueError):
        return None
    return paise if 0 <= paise <= MAX_MONEY_PAISE else None


def _valid_date(year: int, month: int, day: int) -> date | None:
    if not (1900 <= year <= 9999 and 1 <= month <= 12):
        return None
    if not (1 <= day <= calendar.monthrange(year, month)[1]):
        return None
    return date(year, month, day)


def _strip_match(text: str, m: re.Match[str]) -> str:
    return f"{text[:m.start()]} {text[m.end():]}"


def _extract_expiry(text: str) -> tuple[str, date | None, str | None, bool]:
    """Return (remaining_text, exact_expiry_date, partial_hint, invalid_seen)."""
    m = _ISO_EXPIRY.search(text) or _BARE_ISO.search(text)
    if m:
        y, mo, d = (int(p) for p in m.group(1).split("-"))
        parsed = _valid_date(y, mo, d)
        return _strip_match(text, m), parsed, (None if parsed else m.group(1)), (parsed is None)
    m = _DMY_EXPIRY.search(text)
    if m:
        d, mo, y = int(m.group(1)), int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return _strip_match(text, m), parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _TEXT_DMY_EXPIRY.search(text) or _TEXT_DMY_COMPACT_EXPIRY.search(text)
    if m:
        d, mo, y = int(m.group(1)), _MONTHS[m.group(2).lower()], int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return _strip_match(text, m), parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _TEXT_MDY_EXPIRY.search(text)
    if m:
        mo, d, y = _MONTHS[m.group(1).lower()], int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return _strip_match(text, m), parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _SPACED_DMY_EXPIRY.search(text)
    if m:
        d, mo, y = int(m.group(1)), int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return _strip_match(text, m), parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    # Month + year only: keep exact expiry_on blocked (None) and pass hint so the owner picks the exact day.
    m = _MY_EXPIRY.search(text)
    if m:
        mo, y = int(m.group(1)), int(m.group(2))
        hint = f"{y:04d}-{mo:02d}" if 1 <= mo <= 12 else m.group(0).strip()
        return _strip_match(text, m), None, hint, False
    m = _TEXT_MY_EXPIRY.search(text)
    if m:
        hint = f"{m.group(2)}-{_MONTHS[m.group(1).lower()]:02d}"
        return _strip_match(text, m), None, hint, False
    return text, None, None, False


def _token_number(tok: str) -> int | None:
    if tok.isdigit():
        v = int(tok)
        return v if 1 <= v <= MAX_QTY else None
    return INVENTORY_NUMBERS.get(tok)


def _match_pack(words: list[str], cat: Catalogue) -> tuple[list[str], str, set[int]]:
    """Find the longest matching catalogue alias inside `words`. Returns (candidate_ids, matched_label, span_indices)."""
    stemmed = [stem(w) for w in words]
    best: tuple[int, int, list[str], str] | None = None
    for i in range(len(stemmed)):
        for length in range(min(cat.max_len, len(stemmed) - i), 0, -1):
            phrase = " ".join(stemmed[i:i + length])
            hits = cat.lookup.get(phrase)
            if not hits and length > 1:
                hits = cat.lookup.get(stem("".join(stemmed[i:i + length])))
            if hits:
                cand = (length, -len(hits), sorted(hits), " ".join(words[i:i + length]))
                if best is None or (cand[0], cand[1]) > (best[0], best[1]):
                    best = cand
                    span = set(range(i, i + length))
                    chosen_span = span
                break
    if best is None:
        return [], "", set()
    return best[2], best[3], chosen_span


def _parse_clause(clause: str, cat: Catalogue) -> VoiceStockRow | None:
    work = clause.strip()
    if not work:
        return None
    row = VoiceStockRow()

    # 1. Exact or partial expiry (never inferred from shelf life).
    work, exp, exp_hint, exp_invalid = _extract_expiry(work)
    row.expiry_on = exp
    row.expiry_hint = exp_hint

    # 2. Batch code (collapse spaces from STT like "batch B 12" -> "B12").
    m = _BATCH.search(work)
    if m:
        code = re.sub(r"\s+", "", m.group(1)).strip()
        if 1 <= len(code) <= MAX_BATCH_LEN:
            row.batch_code = code
        work = _strip_match(work, m)

    # 3. Printed MRP (kept distinct from purchase cost).
    m = _MRP.search(work)
    if m:
        row.mrp_paise = _rupees_to_paise(m.group(1))
        work = _strip_match(work, m)

    # 4. Private purchase cost per pack.
    m = _COST.search(work)
    if m:
        row.purchase_cost_paise = _rupees_to_paise(m.group(1))
        work = _strip_match(work, m)
    else:
        m = _INFORMAL_COST.search(work)
        if m:
            raw_c = m.group(1) or m.group(2)
            row.purchase_cost_paise = _rupees_to_paise(raw_c)
            work = _strip_match(work, m)

    # 5. Cases × units_per_case (explicit only) and dozens.
    m = _CASES_OF.search(work)
    if m:
        c, upc = int(m.group(1)), int(m.group(2))
        if 1 <= c <= MAX_QTY and 1 <= upc <= MAX_QTY and c * upc <= MAX_QTY:
            row.unit_kind = "cases"
            row.cases = c
            row.units_per_case = upc
            row.qty = c * upc
        work = _strip_match(work, m)
    else:
        m = _PER_CASE.search(work)
        if m:
            upc = int(m.group(1))
            if 1 <= upc <= MAX_QTY:
                row.units_per_case = upc
            work = _strip_match(work, m)
        m = _DOZEN_BEFORE.search(work)
        if m:
            if number := m.group("number"):
                numerator, denominator = Decimal(number).as_integer_ratio()
            else:
                numerator, denominator = INVENTORY_NUMBERS[tokens(m.group("word"))[0]], 1
            qty, remainder = divmod(numerator * 12, denominator)
            if remainder == 0 and 1 <= qty <= MAX_QTY:
                row.qty = qty
                row.unit_kind = "packs"
            work = _strip_match(work, m)

    # 6. Catalogue alias match + remaining quantity / unit detection.
    words = tokens(work)
    if (not words and row.qty is None and row.cases is None and row.batch_code is None
            and row.expiry_on is None and row.expiry_hint is None and row.mrp_paise is None
            and row.purchase_cost_paise is None):
        return None
    cands, label, span = _match_pack(words, cat)
    if len(cands) > 1 and row.mrp_paise is not None and cat.in_paise:
        narrowed = [cid for cid in cands if cat.by_id[cid].price == row.mrp_paise]
        if narrowed:
            cands = narrowed
    row.candidates = cands
    if len(cands) == 1:
        row.item_id = cands[0]
        row.spoken_label = cat.by_id[cands[0]].label
    elif cands:
        row.spoken_label = label

    remaining = [w for i, w in enumerate(words) if i not in span]
    if row.cases is None and row.qty is None:
        saw_case = any(w in CASE_WORDS for w in remaining)
        for idx, w in enumerate(remaining):
            n = _token_number(w)
            if n is None:
                continue
            next_w = remaining[idx + 1] if idx + 1 < len(remaining) else ""
            if next_w in CASE_WORDS or (saw_case and next_w not in PACK_WORDS):
                row.unit_kind = "cases"
                row.cases = n
                if row.units_per_case is not None and n * row.units_per_case <= MAX_QTY:
                    row.qty = n * row.units_per_case
                break
            row.qty = n
            row.unit_kind = "packs"
            break
    elif row.cases is not None and row.units_per_case is not None and row.qty is None and row.cases * row.units_per_case <= MAX_QTY:
        row.qty = row.cases * row.units_per_case

    # Drop noise-only fragments that matched neither a pack nor any structured field.
    if not cands and row.qty is None and row.cases is None and row.batch_code is None and row.expiry_on is None and row.mrp_paise is None and row.purchase_cost_paise is None:
        return None

    # 7. Populate missing/uncertain fields explicitly so the owner fixes them before confirming.
    if not cands:
        row.missing_fields.append("item_id")
    elif len(cands) > 1:
        row.missing_fields.append("item_id")
        row.uncertain_fields.append("item_id")
    if row.unit_kind == "cases" and row.units_per_case is None:
        row.missing_fields.append("units_per_case")
    if row.qty is None:
        row.missing_fields.append("qty")
    if row.mrp_paise is None:
        row.missing_fields.append("mrp_paise")
    elif row.item_id is not None and cat.in_paise and row.mrp_paise != cat.by_id[row.item_id].price:
        row.uncertain_fields.append("mrp_paise")
    if row.purchase_cost_paise is None:
        row.missing_fields.append("purchase_cost_paise")
    if row.batch_code is None:
        row.missing_fields.append("batch_code")
    if row.expiry_on is None:
        row.missing_fields.append("expiry_on")
        if row.expiry_hint or exp_invalid:
            row.uncertain_fields.append("expiry_on")
    return row


def _is_field_continuation(row: VoiceStockRow) -> bool:
    """True when a clause carries only metadata fields (batch/MRP/cost/expiry) with no item or quantity."""
    return not row.candidates and row.qty is None and row.cases is None


def _recompute_flags(row: VoiceStockRow, cat: Catalogue, exp_invalid: bool = False) -> None:
    row.missing_fields.clear()
    row.uncertain_fields.clear()
    if not row.candidates:
        row.missing_fields.append("item_id")
    elif len(row.candidates) > 1:
        row.missing_fields.append("item_id")
        row.uncertain_fields.append("item_id")
    if row.unit_kind == "cases" and row.units_per_case is None:
        row.missing_fields.append("units_per_case")
    if row.qty is None:
        row.missing_fields.append("qty")
    if row.mrp_paise is None:
        row.missing_fields.append("mrp_paise")
    elif row.item_id is not None and cat.in_paise and row.mrp_paise != cat.by_id[row.item_id].price:
        row.uncertain_fields.append("mrp_paise")
    if row.purchase_cost_paise is None:
        row.missing_fields.append("purchase_cost_paise")
    if row.batch_code is None:
        row.missing_fields.append("batch_code")
    if row.expiry_on is None:
        row.missing_fields.append("expiry_on")
        if row.expiry_hint or exp_invalid:
            row.uncertain_fields.append("expiry_on")


def _try_merge_fields(prev: VoiceStockRow, cont: VoiceStockRow, cat: Catalogue) -> bool:
    """Attach a field-only comma clause (e.g. ', batch M12, MRP 14') onto `prev` when fields don't collide."""
    fields = ("mrp_paise", "purchase_cost_paise", "batch_code", "expiry_on", "expiry_hint")
    for name in fields:
        if getattr(cont, name) is not None and getattr(prev, name) is not None:
            return False
    was_invalid = ("expiry_on" in prev.uncertain_fields and prev.expiry_hint is None) or (
        "expiry_on" in cont.uncertain_fields and cont.expiry_hint is None
    )
    for name in fields:
        val = getattr(cont, name)
        if val is not None:
            setattr(prev, name, val)
    _recompute_flags(prev, cat, exp_invalid=was_invalid and prev.expiry_on is None)
    return True


def parse_stock_voice(text: str, cat: Catalogue) -> list[VoiceStockRow]:
    """Parse a Hindi, English, or mixed inventory transcript into at most MAX_ROWS editable draft rows."""
    cleaned = (text or "").strip()[:MAX_TEXT_LEN]
    if not cleaned:
        return []
    rows: list[VoiceStockRow] = []
    for clause in _CLAUSE_SPLIT.split(cleaned):
        parsed = _parse_clause(clause, cat)
        if parsed is None:
            continue
        if rows and _is_field_continuation(parsed) and _try_merge_fields(rows[-1], parsed, cat):
            continue
        if len(rows) >= MAX_ROWS:
            break
        rows.append(parsed)
    return rows
