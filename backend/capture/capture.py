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
from dataclasses import dataclass, field

from capture.catalogue import SEED, Catalogue, stem, tokens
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
    # English (task 36)
    "leave it", "dont want", "don't want", "dont need", "don't need", "not needed", "remove it", "remove that",
    "remove",
}
_CANCEL = {" ".join(tokens(p)) for p in CANCEL_PHRASES}
_PREFIX_CANCEL = {" ".join(tokens(p)) for p in (
    "cancel", "remove", "hata do", "hatao", "mat do", "chhod do", "nahi chahiye", "nahin chahiye",
    "हटा दो", "मत दो", "छोड़ दो", "नहीं चाहिए", "dont want", "don't want", "dont need", "don't need", "not needed",
)}
_CANCEL_MAX = max(len(p.split()) for p in _CANCEL)
_DIGITS = re.compile(r"\d{4,}")
# A cancel phrase takes back the last item only when at most this many words came between them ("ek lays, nahi
# rehne do"); further away it may be about an item the rules did not hear, so they take back nothing.
_CANCEL_GAP = 3
# Said right after a number, these make it a price ("bees rupaye ka", "das wala", "ten rupees"), not a quantity.
PRICE_MARKERS = {"rupaye", "rupay", "rupee", "rupees", "rupiya", "rs", "ka", "ki", "wala", "waala", "wali", "waali",
                 "₹", "रुपये", "रुपए", "का", "की", "वाला", "वाली"}
# Said right before a number, these make it a price ("Rs 10 Lays", "₹ 20 Good Day").
PRICE_BEFORE = {"rs", "₹", "inr"}
# One token that is a price: "₹20", "rs10", "10rs", "20rupees". "20/-" is read as "₹20" before the words are split.
_PRICE_TOKEN = re.compile(r"^(?:₹|rs|inr)(\d{1,4})$|^(\d{1,4})(?:₹|rs|rupees?)$")
_SLASH_DASH = re.compile(r"(\d{1,4})\s*/-")
_RS_DOT = re.compile(r"\b(rs|inr)\.", re.IGNORECASE)  # "Rs. 20": the dot is not the end of a clause
_CLAUSE = re.compile(r"[,;:?!।|]+|\.(?!\d)")  # where a speech engine's punctuation ends a clause
SEP = "<,>"  # a clause break as a token: a count before it is the previous item's ("Bournvita 2, Lays")
# Words that may stand between a count and its item ("two packets of Lays", "do bade packet maggi"), or follow a
# count said after the item ("Lays, five packets").
UNITS = {"packet", "packets", "pack", "packs", "pkt", "pkts", "paket", "piece", "pieces", "pc", "pcs", "bottle",
         "bottles", "bar", "bars", "box", "boxes", "sachet", "sachets", "pouch", "pouches", "tube", "tubes", "tin",
         "tins", "can", "cans", "jar", "jars", "kilo", "kilos", "kg", "kgs", "litre", "litres", "liter", "liters",
         "ltr", "dabba", "dabbe", "पैकेट", "डिब्बा"}
FILLERS = UNITS | {"of", "the", "small", "big", "large", "bade", "bada", "badi", "chhota", "chhote", "chhoti", "more",
                   "extra", "wala", "wale", "wali", "waale", "ke", "ka", "ki", "के", "का", "की", "वाला", "वाले", SEP}
# What a product is, said after its name ("Good Day biscuit 4", "Dettol soap, two"): passed over before a count.
CHIPS_NAMES = {"chips", "चिप्स", "चिपस"}
GENERIC = {"biscuit", "biscuits", "noodle", "noodles", "chip", "chips", "soap", "soaps", "paste", "chocolate",
           "chocolates", "powder", "drink", "drinks", "water", "packet", "packets", "pack"}
# After a count said after the item: these end it ("Maggi two and Lays three", "Lays five please").
JOINERS = {"and", "aur", "plus", "also", "then", "fir", "phir", "please", "pls", "only", "bas", "ji", "with", "और", SEP}
# Said between an item and its count: "Parle-G times three", "Maggi x 3".
TIMES = {"times", "x", "into", "multiplied", "by"}
# Counts said as phrases. "a"/"an" are 1 too, except before these ("a few", "a lot").
_COUNT_PHRASES = sorted([(("half", "a", "dozen"), 6), (("half", "dozen"), 6), (("a", "couple", "of"), 2),
                         (("couple", "of"), 2), (("a", "couple"), 2), (("a", "pair", "of"), 2), (("pair", "of"), 2),
                         (("a", "dozen"), 12), (("one", "dozen"), 12), (("dozen",), 12)], key=lambda p: -len(p[0]))
_NOT_ARTICLE = {"few", "lot", "little", "bit", "while", "minute", "second", "moment"}
# How English speech engines write some brand names (heard on the S24): matched as the brand.
SOUNDS_LIKE = {"parley": "parle", "parlay": "parle", "parly": "parle", "magi": "maggi", "maggy": "maggi",
               "kurkurey": "kurkure", "horlick": "horlicks", "चिपस": "चिप्स"}
# Generic Hindi names can be attached to just one pack in stored catalogues. Keep the
# same active pack family as the Romanized name after trying longer, specific aliases.
HINDI_PACK_FAMILIES = {"मैगी": "maggi", "पारले जी": "parle g"}
# Hindi "do" is also "give", and English "do" a verb: never a count before these ("do you have", "do I"), nor after
# an item ("maggi do" = give a Maggi).
_DO = {"do", "dou", "दो"}
_NOT_A_NAME = {"second", "seconds", "sec", "minute", "one", "it", "that", "this", "them", "item", "items", "thing",
               "things", "saman", "cheez", "wo", "woh", "ye", "yeh", "packet", "packets", "pack", "packs", "of", "the"}
SIZES = {"chhota", "chhote", "chhoti", "bada", "bade", "badi", "small", "big", "large", "family"}
_A_MOMENT = {"second", "seconds", "sec", "secs", "minute", "minutes", "min", "moment", "mint"}
_GIVE = {"de", "dila", "dilwa", "rakh", "bata", "kar", "nikal", "dikha", "pakda", "bhej"}
_NOT_AFTER_DO = {"you", "u", "we", "i", "they", "it", "not", "have", "get", "this", "that", "me", "us", "one"}


@dataclass
class Line:
    qty: int
    candidates: list[str]  # item ids; more than one means "not sure which pack"
    heard: str = ""
    source: str = "rules"  # which parser decided the line: "rules" or "llm" (stored per counter line)
    qty_said: bool = True  # False when the rule parser heard no number and took 1
    price_said: int | None = None  # a price said with the item ("₹20 Good Day"), in rupees: never its count
    named: list[str] | None = field(default=None, compare=False, repr=False)  # the ids its name meant, before a price
    qty_after: bool = field(default=False, compare=False, repr=False)  # the count came after the item ("Maggi two")
    group: str | None = field(default=None, compare=False, repr=False)  # pause/utterance cluster id for pool matching
    utterance: str | None = field(default=None, compare=False, repr=False)  # transcript boundary inside a cluster

    def to_dict(self) -> dict:
        return {"qty": self.qty, "candidates": self.candidates, "heard": self.heard}


def clean_heard(text: str) -> str:
    """Matched words only, no phone numbers or other long digit runs, at most 60 characters."""
    return _DIGITS.sub("", text).strip()[:60]


def rule_parse(transcript: str, catalogue: Catalogue = SEED) -> list[Line]:
    """Greedy longest-name match over the transcript, with counts said before or after an item, and prices.

    "do" is both the number 2 and "give"; it only counts as a number when an item follows it.
    A cancel phrase right after an item removes that item.
    """
    return _rule_parse(transcript, catalogue)[0]


def words(transcript: str) -> list[str]:
    """The transcript's tokens, with a clause break (`SEP`) where the speech engine put punctuation."""
    text = _RS_DOT.sub(r"\1 ", _SLASH_DASH.sub(r"₹\1", transcript))
    out: list[str] = []
    for clause in _CLAUSE.split(text):
        got = tokens(clause)
        if got:
            out += [*got, SEP]
    return out[:-1]


@dataclass
class _Num:
    value: int
    size: int  # tokens it takes
    price: bool  # a price ("₹20", "ten rupees"), not a count


def _value(t: str | None) -> int | None:
    """A number word or digits (any size: a price may be ₹56; a count is capped later)."""
    if t is None:
        return None
    if t in NUMBER_WORDS:
        return NUMBER_WORDS[t]
    return int(t) if t.isdigit() and len(t) <= 4 else None


def _number_at(toks: list[str], i: int) -> _Num | None:
    """A count or a price starting at token i, if there is one."""
    t = toks[i]
    nxt = toks[i + 1] if i + 1 < len(toks) else None
    m = _PRICE_TOKEN.match(t)
    if m:
        return _Num(int(m.group(1) or m.group(2)), 1, True)
    if t in PRICE_BEFORE and _value(nxt) is not None:
        return _Num(_value(nxt) or 0, 2, True)
    for phrase, v in _COUNT_PHRASES:
        if tuple(toks[i:i + len(phrase)]) == phrase:
            return _Num(v, len(phrase), False)
    if t in ("a", "an"):
        return None if nxt in _NOT_ARTICLE else _Num(1, 1, False)
    v = _value(t)
    if v is None:
        return None
    if t in _DO and (nxt in _NOT_AFTER_DO or (i > 0 and toks[i - 1] in _GIVE)):
        return None  # "do you have", and Hindi "de do" / "dila do" ("give"), not two
    if nxt in _A_MOMENT:
        return None  # "one second", "ek minute": a wait, not a count
    if t == "tin" and (nxt == "of" or (i > 0 and toks[i - 1] in ("a", "an"))):
        return None  # "a tin of Bournvita": a tin, not three
    after = toks[i + 2] if i + 2 < len(toks) else None
    if nxt in PRICE_MARKERS and not (nxt in PRICE_BEFORE and _value(after) is not None):
        return _Num(v, 2, True)  # "ten rupees", "das wala"; but in "5 Rs 10 Surf" the 5 is a count
    if v < 1 or (t.isdigit() and v > MAX_QTY):
        return None  # a long number said alone is not a count (a price or a phone number)
    return _Num(v, 1, False)


def _narrow(line: Line, rupees: int, catalogue: Catalogue) -> None:
    """The packs at this price, if any is; otherwise all of them (the amount paid decides)."""
    line.candidates = [c for c in line.candidates if catalogue.rupees(c) == rupees] or line.candidates
    line.price_said = rupees


class _Reader:
    """One transcript, read left to right."""

    def __init__(self, transcript: str, catalogue: Catalogue) -> None:
        self.cat = catalogue
        self.toks = words(transcript)
        self.stems = [stem(SOUNDS_LIKE.get(t, t)) for t in self.toks]

    def item_at(self, j: int) -> tuple[list[str], int] | None:
        """The longest catalogue name starting at token j: its ids and length. Two words written apart that a name
        writes as one count too ("born vita" is "bornvita")."""
        for n in range(min(self.cat.max_len, len(self.toks) - j), 0, -1):
            if SEP in self.toks[j:j + n]:
                continue
            # A bare English "chip" should not inherit the plural snack alias ("chip repair").
            key = " ".join(self.stems[j:j + n])
            cands = self.cat.index.get(key) if n == 1 and self.toks[j] == "chip" else self.cat.lookup.get(key)
            family = HINDI_PACK_FAMILIES.get(key)
            if family:
                cands = (cands or frozenset()) | self.cat.lookup.get(family, frozenset())
            if cands:
                return sorted(cands), n
        if j + 1 < len(self.toks) and SEP not in self.toks[j:j + 2]:
            cands = self.cat.lookup.get(stem(self.toks[j] + self.toks[j + 1]))
            if cands:
                return sorted(cands), 2
        return None

    def sized(self, j: int, n: int, size: str, cands: list[str], name: str | None = None) -> list[str]:
        """The candidates the catalogue gives the name with this size word ("surf chhota"), if they are a narrower
        subset; else the same candidates."""
        base = name if name is not None else " ".join(self.stems[j:j + n])
        key = " ".join(stem(t) for t in base.split()) + " " + stem(size)
        got = self.cat.lookup.get(key)
        return sorted(got) if got and set(got) < set(cands) else cands

    def skip(self, j: int, over: set[str]) -> int:
        while j < len(self.toks) and self.toks[j] in over:
            j += 1
        return j

    def count_after(self, j: int, explicit: bool = False) -> tuple[_Num, int] | None:
        """A count said after an item, starting at token j (after its name and any generic noun): the number and
        where it ends. None if the number there is the next item's, or there is none."""
        toks = self.toks
        while j < len(toks) and toks[j] in TIMES:
            j, explicit = j + 1, True
        if j >= len(toks):
            return None
        m = re.fullmatch(r"x(\d{1,2})", toks[j])
        num = _Num(int(m.group(1)), 1, False) if m else _number_at(toks, j)
        if num is None or toks[j] in ("a", "an") or (toks[j] in _DO and not explicit):
            return None
        end = j + num.size
        nxt = toks[end] if end < len(toks) else None
        if explicit or nxt is None or (nxt in JOINERS and nxt not in UNITS):
            return num, end
        # Past any unit and "of": another item there owns the number or price ("Surf, teen packet Maggi", "Surf, Rs 20
        # Good Day"); a joiner or a clause break there means it was this item's ("Surf, two packets and Good Day").
        after = self.skip(end, FILLERS - {SEP})
        hit = self.item_at(after) if after < len(toks) else None
        if hit is None:
            return num, end
        # Another item follows: the number is its count ("Maggi two Lays"), unless that item has a count after it
        # too, which says this customer counts after the name ("Maggi three Surf five").
        if self.count_after(self.skip(after + hit[1], GENERIC)) is not None:
            return num, end
        return None


def _rule_parse(transcript: str, catalogue: Catalogue) -> tuple[list[Line], dict[str, set[str]], list[Line]]:
    """The rule parser's lines, cancelled ids with heard tokens, and standalone removals."""
    rd = _Reader(transcript, catalogue)
    toks = rd.toks
    cancelled: dict[str, set[str]] = {}
    lines: list[Line] = []
    popped: list[Line] = []
    prefix_removals: list[Line] = []
    pending: _Num | None = None  # a count said before the next item
    loose = 0  # words since it that are neither fillers nor a price
    price: int | None = None  # a price said before the next item
    last_end = -1  # token index just after the previous item (and its count, if said after it)
    i = 0
    while i < len(toks):
        cancel = next((n for n in range(min(_CANCEL_MAX, len(toks) - i), 0, -1)
                       if " ".join(toks[i:i + n]) in _CANCEL), 0)
        if cancel:
            phrase_norm = " ".join(toks[i:i + cancel])
            gap = sum(1 for t in toks[max(last_end, 0):i] if t != SEP)
            if lines and gap <= _CANCEL_GAP:
                gone = lines.pop()
                # "ek colgate aur dairy milk, colgate cancel": the name is said again to take back the earlier
                # mention in this utterance, so that mention goes too (only the count said, if one was).
                earlier = next((ln for ln in reversed(lines)
                                if not set(ln.named or ln.candidates).isdisjoint(gone.candidates)), None)
                if earlier is not None:
                    take = gone.qty if gone.qty_said else earlier.qty
                    if earlier.qty > take:
                        earlier.qty -= take
                    else:
                        del lines[next(k for k, ln in enumerate(lines) if ln is earlier)]
                else:
                    popped.append(gone)
                for c in gone.candidates:
                    cancelled.setdefault(c, set()).update(tokens(gone.heard))
                pending, price = None, None
                i += cancel
                continue
            if phrase_norm in _PREFIX_CANCEL:
                k = i + cancel
                prefix_skip = FILLERS | {"the", "that", "this", "ye", "yeh", "wo", "woh"}
                j = rd.skip(k, prefix_skip)
                rem_pending: _Num | None = None
                rem_price: int | None = None
                rem_loose = 0
                matched_prefix = False
                while j < len(toks) and j - k <= 4:
                    num_rem = _number_at(toks, j)
                    if num_rem is not None and num_rem.price:
                        rem_price = num_rem.value
                        j = rd.skip(j + num_rem.size, prefix_skip)
                        continue
                    if num_rem is not None:
                        rem_pending, rem_loose = num_rem, 0
                        j = rd.skip(j + num_rem.size, prefix_skip)
                        continue
                    hit_rem = rd.item_at(j)
                    if hit_rem is not None:
                        cands, n = hit_rem
                        if j > k and toks[j - 1] in SIZES:
                            cands = rd.sized(j, n, toks[j - 1], cands)
                        said_rem = rem_pending is not None and rem_loose <= 1
                        rem_line = Line(
                            qty=min(rem_pending.value if said_rem and rem_pending is not None else 1, MAX_QTY),
                            candidates=cands,
                            heard=clean_heard(" ".join(toks[j:j + n])),
                            qty_said=said_rem,
                            named=cands,
                        )
                        if rem_price is not None:
                            _narrow(rem_line, rem_price, catalogue)
                        end_rem = j + n
                        if not rem_line.qty_said:
                            got_rem = rd.count_after(rd.skip(end_rem, GENERIC | {SEP}))
                            if got_rem is not None:
                                num_a, end_a = got_rem
                                unit_a = end_a < len(toks) and toks[end_a] in UNITS
                                explicit_a = any(t in TIMES for t in toks[end_rem:end_a])
                                if num_a.price or (
                                    not (unit_a or explicit_a)
                                    and num_a.value >= 5
                                    and any(catalogue.rupees(c) == num_a.value for c in rem_line.candidates)
                                ):
                                    _narrow(rem_line, num_a.value, catalogue)
                                else:
                                    rem_line.qty = min(num_a.value, MAX_QTY)
                                    rem_line.qty_said = True
                                    rem_line.qty_after = True
                                end_rem = end_a + 1 if unit_a else end_a
                        prefix_removals.append(rem_line)
                        for c in rem_line.candidates:
                            cancelled.setdefault(c, set()).update(tokens(rem_line.heard))
                        pending, price, loose = None, None, 0
                        i = last_end = end_rem
                        matched_prefix = True
                        break
                    if toks[j] in SIZES:
                        j += 1
                        continue
                    rem_loose += 1
                    if rem_loose > 1:
                        break
                    j += 1
                if matched_prefix:
                    continue
            # Too far from the last item the rules heard: it may take back one they missed, so nothing goes.
            pending, price = None, None
            i += cancel
            continue
        hit = rd.item_at(i)
        if hit is not None:
            cands, n = hit
            if i > 0 and toks[i - 1] in SIZES:
                cands = rd.sized(i, n, toks[i - 1], cands)  # "ek chhota surf": the small pack
            phrase = " ".join(toks[i:i + n])
            # A count binds to the item when at most one other word stands between them (fillers and a price don't
            # count: "two packets of Lays", "ek das wala lays"). Further away it is dropped: "do you have Maggi" is
            # one Maggi, not two.
            said = pending is not None and loose <= 1
            prev = lines[-1] if lines else None
            named = prev.named or prev.candidates if prev is not None else []
            if prev is not None and i == last_end and pending is None and price is None \
                    and (set(cands) <= set(named) or set(named) <= set(cands)):
                # "Maggi noodles", "dairy milk chocolate": two names for the same thing, said back to back. The
                # wider set stays (narrowed by a price said with it), so the amount paid still picks the pack.
                # A generic word after a specific brand describes that item ("some other brand chips").
                if phrase in CHIPS_NAMES and prev.heard not in CHIPS_NAMES:
                    wide = named
                elif prev.heard in CHIPS_NAMES and phrase not in CHIPS_NAMES:
                    wide = cands
                else:
                    wide = sorted(set(named) | set(cands))
                prev.named = wide
                prev.candidates = wide if prev.price_said is None else (
                    [candidate for candidate in prev.candidates if candidate in wide] or wide)
                prev.heard = clean_heard(prev.heard + " " + phrase)
                line = prev
            else:
                line = Line(qty=min(pending.value if said and pending is not None else 1, MAX_QTY),
                            candidates=cands, heard=clean_heard(phrase), qty_said=said, named=cands)
                if price is not None:
                    _narrow(line, price, catalogue)
                lines.append(line)
            pending, price, loose = None, None, 0
            i = last_end = i + n
            if not line.qty_said:
                got = rd.count_after(rd.skip(i, GENERIC | {SEP}))
                if got is not None:
                    num, end = got
                    unit = end < len(toks) and toks[end] in UNITS
                    explicit = any(t in TIMES for t in toks[i:end])
                    if num.price or (not (unit or explicit) and num.value >= 5
                                     and any(catalogue.rupees(c) == num.value for c in line.candidates)):
                        _narrow(line, num.value, catalogue)  # "Good Day 20": the ₹20 pack, not twenty packs
                    else:
                        line.qty, line.qty_said, line.qty_after = min(num.value, MAX_QTY), True, True
                    i = last_end = end + 1 if unit else end
                    if i < len(toks) and toks[i] in SIZES and len(line.candidates) > 1:
                        # "surf 1 chhota": the size said after the count is the item's
                        line.candidates = rd.sized(0, 0, toks[i], line.candidates, name=line.heard)
                        i = last_end = i + 1
            continue
        num = _number_at(toks, i)
        if num is not None and num.price:
            # Said right after an item with no other item to come ("Lays, the 10 rupee pack"): that item's pack.
            ahead = rd.skip(i + num.size, FILLERS)
            next_item = ahead < len(toks) and rd.item_at(ahead) is not None
            if lines and rd.skip(last_end, FILLERS) >= i and not next_item:
                _narrow(lines[-1], num.value, catalogue)
            else:
                price = num.value
            i += num.size
            continue
        if num is not None:
            pending, loose = num, 0
            i += num.size
            continue
        if toks[i] not in FILLERS:
            loose += 1
        i += 1
    removals = list(prefix_removals)
    if not lines and popped:
        removals.extend(popped)
    return _merge(lines), cancelled, _merge(removals)


def _merge(lines: list[Line]) -> list[Line]:
    """Combine repeated mentions of the same candidate set ("ek parle ... ek parle")."""
    out: list[Line] = []
    for ln in lines:
        for o in out:
            if o.candidates == ln.candidates:
                o.qty = min(o.qty + ln.qty, MAX_QTY)
                o.qty_said = o.qty_said or ln.qty_said
                o.qty_after = False  # a sum of two mentions: no single count to replace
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
    "ek/one/एक 1, do/two/दो 2 (\"do\" is 2 when an item follows it, otherwise it means \"give\"; English \"do you\" / \"do I\" is no number), teen/तीन 3, "
    "char/चार 4, paanch/पांच 5, chhe/छह 6, saat/सात 7, aath/आठ 8, nau/नौ 9, das/दस 10. "
    "Use qty 1 only when no number is said for that item. "
    'Example: "5 lays ke packet aur do maggi" gives Lay\'s with qty 5 and Maggi with qty 2. '
    'English: "a"/"an" is 1, "a couple of" 2, "a dozen" 12, "half a dozen" 6. A count may come after the item '
    '("Lays, five packets", "Maggi two", "Parle-G times three"). "to", "too" and "for" are never numbers '
    '("I want to buy Maggi" is 1 Maggi). A price names the pack, never the count: "₹20 Good Day", '
    '"the 10 rupee pack", "Rs 10 Lays", "das wala" (the pack at that price, qty 1 unless a count is said). '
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


def _llm_parse_ops(transcript: str, catalogue: Catalogue = SEED,
                   timeout: float = 12.0) -> tuple[list[Line], list[Line]] | None:
    if not llm.available():
        return None
    data = llm.chat_json(SYSTEM_PROMPT, f"Catalogue:\n{_catalogue_text(catalogue)}\n\nTranscript: {transcript}",
                         schema=bill_schema(catalogue.ids), timeout=timeout)
    if not data or not isinstance(data.get("lines"), list):
        return None
    if not data["lines"]:
        return [], []  # a real answer: no items in these words
    out: list[Line] = []
    removed: list[Line] = []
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
            matched = [o for o in out if o.candidates == cands]
            if matched:
                out = [o for o in out if o.candidates != cands]
            else:
                removed.append(Line(qty=qty, candidates=cands, heard=clean_heard(str(raw.get("heard", ""))),
                                    source="llm"))
            continue
        out.append(Line(qty=qty, candidates=cands, heard=clean_heard(str(raw.get("heard", ""))), source="llm"))
    if not out and not removed:
        return None
    return _merge(out), _merge(removed)


def llm_parse(transcript: str, catalogue: Catalogue = SEED, timeout: float = 12.0) -> list[Line] | None:
    got = _llm_parse_ops(transcript, catalogue=catalogue, timeout=timeout)
    if got is None:
        return None
    adds, removed = got
    if not adds and removed:
        return None
    return adds


_DEFAULT_LLM_PARSE = llm_parse


def parse(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
          llm_timeout: float = 12.0) -> tuple[list[Line], str]:
    """Return (lines, parser_used): the rule parser's lines plus any the model found that the rules did not."""
    return parse_answered(transcript, use_llm, catalogue, llm_timeout)[:2]


def parse_answered(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
                   llm_timeout: float = 12.0) -> tuple[list[Line], str, bool]:
    """(lines, whose lines they are, whether the model answered)."""
    lines, _, parser, answered = parse_with_removals(transcript, use_llm, catalogue, llm_timeout)
    return lines, parser, answered


def parse_with_removals(transcript: str, use_llm: bool = True, catalogue: Catalogue = SEED,
                        llm_timeout: float = 12.0) -> tuple[list[Line], list[Line], str, bool]:
    """(lines, removals, whose lines they are, whether the model answered).

    The rule parser's lines win, quantity included: the small model often drops a spoken quantity ("5 lays" -> 1),
    the rules never do (task 34a, `evals/results/REPORT.md`). The model only
    - adds a line the rules missed: one whose candidates share no id with a rule line, and that is not a mention the
      customer took back ("ek lays, nahi rehne do"; this holds when the rules found nothing too);
    - gives the quantity of a rule line whose count the rules did not hear right before the item ("maggi, four
      packets" when the rules could not tie the count to the item), when exactly one model line overlaps it; never a
      price said with the item ("₹20 Good Day"), and only a count that was said;
    - corrects a count the rules tied after the item ("Maggi two, Parle-G three"), unless that count is another
      line's;
    - adds a removal line when a follow-up utterance cancels an item that only the model understood.
    """
    if use_llm:
        if llm_parse is not _DEFAULT_LLM_PARSE:
            patched = llm_parse(transcript, catalogue, timeout=llm_timeout)
            got_ops = (patched, []) if patched is not None else None
        else:
            got_ops = _llm_parse_ops(transcript, catalogue, timeout=llm_timeout)
    else:
        got_ops = None
    got_adds, got_removed = got_ops if got_ops is not None else ([], [])
    lines, cancelled, removals = _rule_parse(transcript, catalogue)

    def taken_back(m: Line) -> bool:  # the same mention the rules saw cancelled (or one the model gave no words for)
        said = set(tokens(m.heard))
        return any(c in cancelled and (not said or said & cancelled[c]) for c in m.candidates)

    model = [m for m in got_adds if not taken_back(m)]
    # The model may give a count only if one was said ("maggi, I said four"): never from "to", "for" or "do you"
    # (task 36), which the rules read as no number at all.
    toks = words(transcript)
    counts: set[int] = set()
    j = 0
    while j < len(toks):  # whole spans: the 10 in "Rs 10" is part of a price, not a count
        n = _number_at(toks, j)
        if n is not None and not n.price:
            counts.add(n.value)
        j += n.size if n is not None else 1
    said_for = [(o.qty if o.qty_said else None) for o in lines]  # before any change below
    for k, ln in enumerate(lines):
        overlap = [m for m in model if not set(m.candidates).isdisjoint(ln.candidates)]
        if len(overlap) != 1 or overlap[0].qty in (ln.qty, ln.price_said) or overlap[0].qty not in counts:
            continue
        # A count the rules tied after the item ("Maggi two, Parle-G three", "five of them") is the one place the
        # rules may pick the wrong neighbour, so the model may correct it, but never to a count the rules gave another
        # item (main billed "Maggi two, Parle-G three" as two Parle-G; task 36).
        others = {q for i, q in enumerate(said_for) if i != k and q is not None}
        if overlap[0].qty not in others and (not ln.qty_said or ln.qty_after):
            ln.qty, ln.source = overlap[0].qty, "llm"
    ruled = set().union(*(ln.candidates for ln in lines))
    for m in model:
        if not ruled.isdisjoint(m.candidates):
            continue
        # A line of its own needs a word that could name something: never "one packets" or "one second" alone
        # (task 36, the 14 Dec eval). Its count, too, must have been said.
        heard = tokens(m.heard)
        if heard and all(t in _NOT_A_NAME or _value(t) is not None for t in heard):
            continue
        if m.qty != 1 and m.qty not in counts:
            m.qty = 1
        lines.append(m)
    # An item the rules already took back inside this utterance is not a removal from earlier lines too.
    ruled_or_removed = set().union(*(ln.candidates for ln in [*lines, *removals]), cancelled)
    for rm in got_removed:
        if not ruled_or_removed.isdisjoint(rm.candidates):
            continue
        heard = tokens(rm.heard)
        if heard and all(t in _NOT_A_NAME or _value(t) is not None for t in heard):
            continue
        if rm.qty != 1 and rm.qty not in counts:
            rm.qty = 1
        removals.append(rm)
    answered = got_ops is not None
    if not lines:
        if got_ops == ([], []) or (removals and all(r.source == "llm" for r in removals)):
            return [], removals, "llm", answered
        return [], removals, "rules", answered
    return lines, removals, "rules" if any(ln.source == "rules" for ln in lines) else "llm", answered
