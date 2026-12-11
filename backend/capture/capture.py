"""Turn what was said at the counter into candidate bill lines.

Two parsers produce the same output shape: a list of Line(qty, candidates).
- llm_parse: an LLM (NVIDIA NIM) constrained by a JSON schema to this shop's catalogue ids.
- rule_parse: a deterministic alias matcher with English and Hindi number words (romanised or Devanagari).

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

NUMBER_WORDS = {
    "ek": 1, "one": 1, "1": 1, "एक": 1,
    "do": 2, "dou": 2, "two": 2, "2": 2, "दो": 2,
    "teen": 3, "tin": 3, "three": 3, "3": 3, "तीन": 3,
    "char": 4, "chaar": 4, "four": 4, "4": 4, "चार": 4,
    "paanch": 5, "panch": 5, "five": 5, "5": 5, "पांच": 5,
    "chhe": 6, "che": 6, "six": 6, "6": 6, "छह": 6, "छः": 6,
    "saat": 7, "seven": 7, "7": 7, "सात": 7,
    "aath": 8, "eight": 8, "8": 8, "आठ": 8,
    "nau": 9, "nine": 9, "9": 9, "नौ": 9,
    "das": 10, "ten": 10, "10": 10, "दस": 10,
}
for _n in range(11, MAX_QTY + 1):
    NUMBER_WORDS[str(_n)] = _n

# Said right after an item, these take it back ("ek maggi... nahi, rehne do").
CANCEL_PHRASES = {
    "rehne do", "rahne do", "nahi chahiye", "nahin chahiye", "cancel", "hata do", "hatao", "mat do", "chhod do",
    "रहने दो", "नहीं चाहिए", "हटा दो", "मत दो", "छोड़ दो",
}
_CANCEL = {" ".join(tokens(p)) for p in CANCEL_PHRASES}
_CANCEL_MAX = max(len(p.split()) for p in _CANCEL)
_DIGITS = re.compile(r"\d{4,}")


@dataclass
class Line:
    qty: int
    candidates: list[str]  # item ids; more than one means "not sure which pack"
    heard: str = ""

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
    idx = catalogue.index
    toks = tokens(transcript)
    lines: list[Line] = []
    pending_qty: int | None = None
    last_end = -1  # token index just after the previous match
    i = 0
    while i < len(toks):
        cancel = next((n for n in range(min(_CANCEL_MAX, len(toks) - i), 0, -1)
                       if " ".join(toks[i:i + n]) in _CANCEL), 0)
        if cancel and lines:
            lines.pop()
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
                    lines.append(Line(qty=min(pending_qty or 1, MAX_QTY), candidates=cands, heard=clean_heard(phrase)))
                pending_qty = None
                last_end = i + n
                i += n
                matched = True
                break
        if matched:
            continue
        tok = toks[i]
        if tok in NUMBER_WORDS:
            pending_qty = NUMBER_WORDS[tok]
        i += 1
    return _merge(lines)


def _merge(lines: list[Line]) -> list[Line]:
    """Combine repeated mentions of the same candidate set ("ek parle ... ek parle")."""
    out: list[Line] = []
    for ln in lines:
        for o in out:
            if o.candidates == ln.candidates:
                o.qty = min(o.qty + ln.qty, MAX_QTY)
                break
        else:
            out.append(ln)
    return out


SYSTEM_PROMPT = (
    "You read a short transcript of a customer ordering at an Indian kirana counter "
    "(Hindi and English mixed; romanised or Devanagari). Return ONLY JSON: "
    '{"lines": [{"op": "add", "qty": <int>, "candidates": [<item ids>], "heard": "<words>"}]}. '
    "Use ONLY item ids from the catalogue given. If the words could mean more than one "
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
        out.append(Line(qty=qty, candidates=cands, heard=clean_heard(str(raw.get("heard", "")))))
    return _merge(out) if out else None


def parse(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
          llm_timeout: float = 12.0) -> tuple[list[Line], str]:
    """Return (lines, parser_used). Falls back to rules if the LLM is off or fails."""
    return parse_answered(transcript, use_llm, catalogue, llm_timeout)[:2]


def parse_answered(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
                   llm_timeout: float = 12.0) -> tuple[list[Line], str, bool]:
    """(lines, whose lines they are, whether the model answered). The model can answer "no items" where the rules
    find some: then the lines are the rules', but nothing failed, so it is not a fallback."""
    got = llm_parse(transcript, catalogue, timeout=llm_timeout) if use_llm else None
    if got:
        return got, "llm", True
    lines = rule_parse(transcript, catalogue)
    return lines, "llm" if got is not None and not lines else "rules", got is not None
