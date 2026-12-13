"""Turn what was said at the counter into candidate bill lines.

Two parsers produce the same output shape: a list of Line(qty, candidates).
- llm_parse: an LLM (NVIDIA NIM) constrained by a JSON schema to this shop's catalogue ids.
- rule_parse: a deterministic alias matcher with English and Hindi number words (romanised or Devanagari).
parse() runs both: the rule parser's lines win, quantity included, and the model only adds items the rules missed.

Neither parser decides prices or pack sizes on its own when the words are ambiguous:
it returns every candidate, and checksum.reconcile() uses the amount paid to decide,
or asks the owner one question.

Guardrails on every parse: ids outside the catalogue are dropped, quantities stay 1-50, and `heard` keeps only
the matched words (at most 60 characters, long digit runs removed), never the whole utterance.
"""
from __future__ import annotations

import re
from dataclasses import dataclass

from capture.catalogue import SEED, Catalogue, tokens
from speech import llm

MAX_QTY = 50

_NUMBER_SPELLINGS = {
    1: ("ek", "one", "एक"),
    2: ("do", "dou", "two", "दो"),
    3: ("teen", "tin", "three", "तीन"),
    4: ("char", "chaar", "four", "चार"),
    5: ("paanch", "panch", "five", "पांच", "पाँच"),
    6: ("chhe", "che", "chhah", "six", "छह", "छः", "छे", "छै"),
    7: ("saat", "seven", "सात"),
    8: ("aath", "eight", "आठ"),
    9: ("nau", "nine", "नौ"),
    10: ("das", "dus", "ten", "दस"),
    # Hindi 11 to 20. Left out on purpose: "tera" (also "yours"), "bara" (too close to "bada", big), "sola", "bis".
    11: ("gyarah", "gyara", "gyaarah", "eleven", "ग्यारह"),
    12: ("barah", "baarah", "twelve", "बारह"),
    13: ("terah", "thirteen", "तेरह"),
    14: ("chaudah", "chauda", "fourteen", "चौदह"),
    15: ("pandrah", "pandra", "fifteen", "पंद्रह", "पन्द्रह"),
    16: ("solah", "sixteen", "सोलह"),
    17: ("satrah", "satra", "seventeen", "सत्रह"),
    18: ("atharah", "athara", "attharah", "eighteen", "अठारह"),
    19: ("unnis", "unees", "unnees", "nineteen", "उन्नीस"),
    20: ("bees", "twenty", "बीस"),
}
# Keys are stored as tokens() makes them (nukta dropped, chandrabindu folded), so every spelling above can match.
NUMBER_WORDS: dict[str, int] = {}
for _n, _words in _NUMBER_SPELLINGS.items():
    for _w in _words:
        for _t in tokens(_w):
            NUMBER_WORDS[_t] = _n
for _n in range(1, MAX_QTY + 1):
    NUMBER_WORDS[str(_n)] = _n

# Said right after an item, these take it back ("ek maggi... nahi, rehne do").
CANCEL_PHRASES = {
    "rehne do", "rahne do", "nahi chahiye", "nahin chahiye", "cancel", "hata do", "hatao", "mat do", "chhod do",
    "रहने दो", "नहीं चाहिए", "हटा दो", "मत दो", "छोड़ दो",
}
_CANCEL = {" ".join(tokens(p)) for p in CANCEL_PHRASES}
_CANCEL_MAX = max(len(p.split()) for p in _CANCEL)
_DIGITS = re.compile(r"\d{4,}")
# A cancel phrase takes back the last item only when at most this many words came between them ("ek lays, nahi
# rehne do"); further away it may be about an item the rules did not hear, so they take back nothing.
_CANCEL_GAP = 3
_QTY_GAP = 2  # a number binds to the item at most this many words after it for sure
# Said right after a number, these make it a price ("bees rupaye ka", "das wala"), not a quantity.
PRICE_MARKERS = {"rupaye", "rupay", "rupee", "rupees", "rupiya", "rs", "ka", "ki", "wala", "waala", "wali", "waali",
                 "₹", "रुपये", "रुपए", "का", "की", "वाला", "वाली"}


@dataclass
class Line:
    qty: int
    candidates: list[str]  # item ids; more than one means "not sure which pack"
    heard: str = ""
    source: str = "rules"  # which parser decided the line: "rules" or "llm" (stored per counter line)
    qty_said: bool = True  # False when the rule parser heard no number and took 1

    def to_dict(self) -> dict:
        return {"qty": self.qty, "candidates": self.candidates, "heard": self.heard}


def clean_heard(text: str) -> str:
    """Matched words only, no phone numbers or other long digit runs, at most 60 characters."""
    return _DIGITS.sub("", text).strip()[:60]


def rule_parse(transcript: str, catalogue: Catalogue = SEED) -> list[Line]:
    """Greedy longest-alias match over the transcript, with a pending quantity.

    "do" is both the number 2 and "give"; it only counts as a number when an item follows it.
    A cancel phrase right after an item removes that item.
    """
    return _rule_parse(transcript, catalogue)[0]


def _rule_parse(transcript: str, catalogue: Catalogue) -> tuple[list[Line], set[str]]:
    """The rule parser's lines, and the item ids a cancel phrase took back, each with the words it was heard as (so
    the model can't bring back that mention, but can still add a later order of the item said in other words)."""
    idx = catalogue.index
    cancelled: dict[str, set[str]] = {}
    toks = tokens(transcript)
    lines: list[Line] = []
    pending_qty: int | None = None
    num_at = -1  # token index of the pending number
    last_end = -1  # token index just after the previous match
    i = 0
    while i < len(toks):
        cancel = next((n for n in range(min(_CANCEL_MAX, len(toks) - i), 0, -1)
                       if " ".join(toks[i:i + n]) in _CANCEL), 0)
        if cancel and lines and i - last_end <= _CANCEL_GAP:
            gone = lines.pop()
            for c in gone.candidates:
                cancelled.setdefault(c, set()).update(tokens(gone.heard))
            pending_qty = None
            i += cancel
            continue
        if cancel:  # too far from the last item the rules heard: it may take back one they missed
            pending_qty = None
            i += cancel
            continue
        matched = False
        for n in range(min(catalogue.max_len, len(toks) - i), 0, -1):
            phrase = " ".join(toks[i:i + n])
            if phrase in idx:
                cands = sorted(idx[phrase])
                if lines and i == last_end and pending_qty is None and lines[-1].candidates == cands:
                    # "dairy milk chocolate": two names for the same thing, said back to back.
                    lines[-1].heard = clean_heard(lines[-1].heard + " " + phrase)
                else:
                    # The count is the item's own only when said right before it (one word may come between:
                    # "do packet maggi"). "Surf, two packets and Good Day": the "two" may be Surf's.
                    said = pending_qty is not None and i - num_at <= _QTY_GAP
                    lines.append(Line(qty=min(pending_qty or 1, MAX_QTY), candidates=cands, heard=clean_heard(phrase),
                                      qty_said=said))
                pending_qty = None
                last_end = i + n
                i += n
                matched = True
                break
        if matched:
            continue
        tok = toks[i]
        if tok in NUMBER_WORDS:
            # "bees rupaye ka parle", "das wala lays": a price, not a count.
            price = i + 1 < len(toks) and toks[i + 1] in PRICE_MARKERS
            pending_qty, num_at = (None if price else NUMBER_WORDS[tok]), i
        i += 1
    return _merge(lines), cancelled


def _merge(lines: list[Line]) -> list[Line]:
    """Combine repeated mentions of the same candidate set ("ek parle ... ek parle")."""
    out: list[Line] = []
    for ln in lines:
        for o in out:
            if o.candidates == ln.candidates:
                o.qty = min(o.qty + ln.qty, MAX_QTY)
                o.qty_said = o.qty_said or ln.qty_said
                break
        else:
            out.append(ln)
    return out


SYSTEM_PROMPT = (
    "You read a short transcript of a customer ordering at an Indian kirana counter "
    "(Hindi and English mixed; romanised or Devanagari). Return ONLY JSON: "
    '{"lines": [{"op": "add", "qty": <int>, "candidates": [<item ids>], "heard": "<words>"}]}. '
    "Use ONLY item ids from the catalogue given. "
    "A digit or a number word said with an item is its quantity; never drop it. Number words: "
    "ek/one/एक 1, do/two/दो 2 (\"do\" is 2 when an item follows it, otherwise it means \"give\"), teen/तीन 3, "
    "char/चार 4, paanch/पांच 5, chhe/छह 6, saat/सात 7, aath/आठ 8, nau/नौ 9, das/दस 10. "
    "Use qty 1 only when no number is said for that item. "
    'Example: "5 lays ke packet aur do maggi" gives Lay\'s with qty 5 and Maggi with qty 2. '
    "If the words could mean more than one "
    "pack size, list every possible id in candidates; never guess a single pack. "
    'If the customer takes an item back ("nahi, rehne do", "cancel"), add a line with "op": "remove" for it. '
    "Ignore chatter, TV noise and words that are not items. Never invent items or prices."
)


def bill_schema(ids: list[str]) -> dict:
    """JSON schema for the constrained output: candidates can only be this shop's ids."""
    return {
        "type": "object",
        "properties": {"lines": {"type": "array", "items": {
            "type": "object",
            "properties": {
                "op": {"type": "string", "enum": ["add", "remove"]},
                "qty": {"type": "integer", "minimum": 1, "maximum": MAX_QTY},
                "candidates": {"type": "array", "items": {"type": "string", "enum": ids}, "minItems": 1},
                "heard": {"type": "string", "maxLength": 60},
            },
            "required": ["op", "qty", "candidates", "heard"],
        }}},
        "required": ["lines"],
    }


def _catalogue_text(catalogue: Catalogue) -> str:
    return "\n".join(f"{it.id}: {it.label}; people say: {', '.join(it.aliases)}" for it in catalogue.items)


def llm_parse(transcript: str, catalogue: Catalogue = SEED, timeout: float = 12.0) -> list[Line] | None:
    if not llm.available():
        return None
    data = llm.chat_json(SYSTEM_PROMPT, f"Catalogue:\n{_catalogue_text(catalogue)}\n\nTranscript: {transcript}",
                         schema=bill_schema(catalogue.ids), timeout=timeout)
    if not data or not isinstance(data.get("lines"), list):
        return None
    if not data["lines"]:
        return []  # a real answer: no items in these words
    out: list[Line] = []
    for raw in data["lines"]:
        if not isinstance(raw, dict):
            continue
        try:
            qty = int(raw.get("qty", 1))
        except (TypeError, ValueError):
            continue
        # Guardrail: drop anything that is not a real catalogue id, and quantities outside 1-50.
        cands = sorted({c for c in raw.get("candidates") or [] if isinstance(c, str) and c in catalogue.by_id})
        if qty < 1 or qty > MAX_QTY or not cands:
            continue
        if raw.get("op") == "remove":
            out = [o for o in out if o.candidates != cands]
            continue
        out.append(Line(qty=qty, candidates=cands, heard=clean_heard(str(raw.get("heard", ""))), source="llm"))
    return _merge(out) if out else None


def parse(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
          llm_timeout: float = 12.0) -> tuple[list[Line], str]:
    """Return (lines, parser_used): the rule parser's lines plus any the model found that the rules did not."""
    return parse_answered(transcript, use_llm, catalogue, llm_timeout)[:2]


def parse_answered(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
                   llm_timeout: float = 12.0) -> tuple[list[Line], str, bool]:
    """(lines, whose lines they are, whether the model answered).

    The rule parser's lines win, quantity included: the small model often drops a spoken quantity ("5 lays" -> 1),
    the rules never do (task 34a, `evals/results/REPORT.md`). The model only
    - adds a line the rules missed: one whose candidates share no id with a rule line, and that is not a mention the
      customer took back ("ek lays, nahi rehne do"; this holds when the rules found nothing too);
    - gives the quantity of a rule line whose count the rules did not hear right before the item ("maggi, four
      packets": the rules read numbers before an item only), when exactly one model line overlaps it.
    If the rules find nothing, the model's lines are used, or its "no items" answer.

    The label is "rules" when the rules decided any line, and "llm" when the model decided every line; each line keeps
    its own `source`. `answered` is False when the model was asked and gave nothing usable.
    """
    got = llm_parse(transcript, catalogue, timeout=llm_timeout) if use_llm else None
    lines, cancelled = _rule_parse(transcript, catalogue)

    def taken_back(m: Line) -> bool:  # the same mention the rules saw cancelled (or one the model gave no words for)
        said = set(tokens(m.heard))
        return any(c in cancelled and (not said or said & cancelled[c]) for c in m.candidates)

    model = [m for m in got or [] if not taken_back(m)]
    for ln in lines:
        overlap = [m for m in model if not set(m.candidates).isdisjoint(ln.candidates)]
        if not ln.qty_said and len(overlap) == 1 and overlap[0].qty != ln.qty:
            ln.qty, ln.source = overlap[0].qty, "llm"
    ruled = set().union(*(ln.candidates for ln in lines))
    lines += [m for m in model if ruled.isdisjoint(m.candidates)]  # model lines that differ stay apart, as before
    answered = got is not None
    if not lines:
        return [], "llm" if got == [] else "rules", answered
    return lines, "rules" if any(ln.source == "rules" for ln in lines) else "llm", answered
