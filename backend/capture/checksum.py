"""The amount paid is a checksum on the bill.

Given candidate lines and the UPI amount, find every way to pick one pack per line so the
bill adds up exactly. One answer: save it. Several answers: ask the owner the single
question that tells them apart. None: say so and ask. Never save a bill on a guess.

`reconcile_pool` adds the noisy-counter case: a TV advert, a second customer or a repeat adds lines that
are not on this customer's bill. If the whole set does not fit, it looks for the fewest lines to leave out
so the rest fits exactly. Such a bill is never saved on its own: the owner confirms it with one tap.

Prices and the amount must be in the same unit (the seed catalogue uses rupees, the API paise).
"""
from __future__ import annotations

import itertools
from collections.abc import Callable
from dataclasses import dataclass, field, replace

from capture.capture import Line
from capture.catalogue import SEED, Catalogue

MAX_POOL = 10          # at most this many recent lines are considered for one payment
MAX_SUBSET_COMBOS = 20000


@dataclass
class Result:
    status: str  # "match" | "ask" | "mismatch" | "cash_confirm" | "empty"
    bill: list[dict] = field(default_factory=list)  # [{"item_id", "qty", "price"}] when resolved
    question: dict | None = None  # {"kind": "pack"|"confirm", "line": i, "heard", "options": [...]}
    heard_total: int | None = None
    paid: int | None = None
    note: str = ""
    used: list[int] | None = None  # indexes of the lines this bill uses (None = all of them)

    def to_dict(self) -> dict:
        return self.__dict__.copy()


def _bill(lines: list[Line], choice: tuple[str, ...], cat: Catalogue) -> list[dict]:
    return [{"item_id": c, "qty": ln.qty, "price": cat.by_id[c].price, "label": cat.by_id[c].label}
            for ln, c in zip(lines, choice)]


def _total(lines: list[Line], choice: tuple[str, ...], cat: Catalogue) -> int:
    return sum(cat.by_id[c].price * ln.qty for ln, c in zip(lines, choice))


def reconcile(lines: list[Line], paid: int | None, max_combos: int = 5000, catalogue: Catalogue = SEED) -> Result:
    cat = catalogue
    if not lines:
        return Result("empty", paid=paid, note="No items heard. Ask the owner to say them (Manual mode).")

    size = 1
    for ln in lines:
        size *= len(ln.candidates)
    combos = list(itertools.islice(itertools.product(*[ln.candidates for ln in lines]), max_combos))
    complete = size <= max_combos  # else a single fit among the first combos proves nothing

    if paid is None:  # cash sale: no amount to check against
        if len(combos) == 1:
            c = combos[0]
            return Result("cash_confirm", bill=_bill(lines, c, cat), heard_total=_total(lines, c, cat),
                          note="Cash sale: no amount to check. Owner confirms the total.")
        return Result("ask", question=_question(lines, combos, cat), note="Cash sale with an unclear pack.")

    fits = [c for c in combos if _total(lines, c, cat) == paid]
    distinct = sorted(set(fits))
    if len(distinct) == 1 and not complete:
        return Result("ask", question=_question(lines, combos, cat), paid=paid,
                      note="Too many pack choices to be sure. One tap narrows it.")
    if len(distinct) == 1:
        c = distinct[0]
        return Result("match", bill=_bill(lines, c, cat), heard_total=paid, paid=paid,
                      note="Items add up to the amount paid.")
    if len(distinct) > 1:
        return Result("ask", question=_question(lines, distinct, cat), paid=paid,
                      note="More than one pack size fits the amount. One tap decides.")
    # Nothing fits: report the nearest reading so the owner sees what was heard.
    nearest = min(combos, key=lambda c: abs(_total(lines, c, cat) - paid))
    near = _total(lines, nearest, cat)
    gap = paid - near
    note = (f"Heard items come to {cat.money(near)}, paid {cat.money(paid)}. "
            + ("Something may be missing." if gap > 0 else "Something may be extra or a wrong pack."))
    return Result("mismatch", bill=_bill(lines, nearest, cat), heard_total=near, paid=paid,
                  question=_question(lines, combos, cat) if len(combos) > 1 else None, note=note)


def reconcile_pool(lines: list[Line], paid: int, catalogue: Catalogue = SEED) -> Result:
    """Try the entire pool, then contiguous pause clusters, complete utterances, and scattered subsets.

    A unique subset at the best rank needs confirmation. Equal-ranked alternatives stay flagged.
    """
    full = reconcile(lines, paid, catalogue=catalogue)
    if full.status != "mismatch" or len(lines) < 2:
        return full
    cat = catalogue
    for keys in ([ln.group for ln in lines], [ln.utterance for ln in lines]):
        if None in keys:
            continue
        runs = [list(run) for _, run in itertools.groupby(range(len(lines)), key=keys.__getitem__)]
        if len(runs) > 1:
            for keep_runs in range(len(runs) - 1, 0, -1):
                found: set[tuple[tuple[int, ...], tuple[str, ...]]] = set()
                budget = MAX_SUBSET_COMBOS
                for start in range(len(runs) - keep_runs + 1):
                    idx = tuple(i for run in runs[start:start + keep_runs] for i in run)
                    sub = [lines[i] for i in idx]
                    for c in itertools.product(*[ln.candidates for ln in sub]):
                        budget -= 1
                        if _total(sub, c, cat) == paid:
                            found.add((idx, c))
                        if budget <= 0:
                            break
                    if budget <= 0 or len(found) > 1:
                        break
                if budget <= 0:
                    return full
                if len(found) == 1:
                    idx, c = found.pop()
                    sub = [lines[i] for i in idx]
                    left = [i for i in range(len(lines)) if i not in idx]
                    return Result(
                        "ask",
                        bill=_bill(sub, c, cat),
                        heard_total=paid,
                        paid=paid,
                        used=list(idx),
                        question={
                            "kind": "confirm",
                            "line": None,
                            "heard": "",
                            "qty": None,
                            "options": [],
                            "bill": _bill(sub, c, cat),
                            "left_out": [{"heard": lines[i].heard, "qty": lines[i].qty} for i in left],
                        },
                        note="These items were said together and add up to the amount paid; the rest were left out. "
                             "Owner confirms.",
                    )
                if len(found) > 1:
                    return full
    for keep in range(len(lines) - 1, 0, -1):
        found: set[tuple[tuple[int, ...], tuple[str, ...]]] = set()
        budget = MAX_SUBSET_COMBOS
        for idx in itertools.combinations(range(len(lines)), keep):
            sub = [lines[i] for i in idx]
            for c in itertools.product(*[ln.candidates for ln in sub]):
                budget -= 1
                if _total(sub, c, cat) == paid:
                    found.add((idx, c))
                if budget <= 0:
                    break
            if budget <= 0 or len(found) > 1:
                break
        if budget <= 0:
            return full  # the search was cut short: a single fit might not be the only one
        if len(found) == 1 and budget > 0:
            idx, c = found.pop()
            sub = [lines[i] for i in idx]
            left = [i for i in range(len(lines)) if i not in idx]
            return Result("ask", bill=_bill(sub, c, cat), heard_total=paid, paid=paid, used=list(idx),
                          question={"kind": "confirm", "line": None, "heard": "", "qty": None, "options": [],
                                    "bill": _bill(sub, c, cat),
                                    "left_out": [{"heard": lines[i].heard, "qty": lines[i].qty} for i in left]},
                          note="These items add up to the amount paid; the rest were left out. Owner confirms.")
        if found:
            return full  # more than one way to fit: don't pick, flag it
    return full


STOCK_NOTE = "More than one pack size fits the amount. The one that fits this shop's stock is first. One tap decides."


def narrow_to_stock(lines: list[Line], in_stock: set[str] | None) -> list[Line] | None:
    """Each line kept to the packs this shop has in stock (task p66). A line where none of its packs is in stock keeps
    them all (the records may be behind a delivery). None when there is nothing to narrow: no stock records for the
    shop, or every candidate already in stock."""
    if not in_stock:
        return None
    out, changed = [], False
    for ln in lines:
        keep = [c for c in ln.candidates if c in in_stock]
        if keep and len(keep) < len(ln.candidates):
            out.append(replace(ln, candidates=keep))
            changed = True
        else:
            out.append(ln)
    return out if changed else None


def with_stock(res: Result, lines: list[Line], in_stock: set[str] | None, again: Callable[[list[Line]], Result]
               ) -> Result:
    """When the amount fits several baskets ("ask" for a pack): if only one of them fits the packs this shop has in
    stock, put that pack first in the owner's choice. The owner still picks with one tap: stock records lag deliveries
    (our tie study saved about 1 in 10 tied bills wrong when a tenth of the true items were missing from the records),
    so stock orders the choice and never decides it. Anything else is returned unchanged."""
    q = res.question
    if res.status != "ask" or not q or q.get("kind") != "pack" or q.get("line") is None:
        return res
    narrowed = narrow_to_stock(lines, in_stock)
    if narrowed is None:
        return res
    alt = again(narrowed)
    if alt.status != "match":
        return res
    used = alt.used if alt.used is not None else list(range(len(lines)))
    if q["line"] not in used:
        return res
    likely = alt.bill[used.index(q["line"])]["item_id"]
    if likely not in {o.get("item_id") for o in q["options"]}:
        return res
    options = sorted(q["options"], key=lambda o: o.get("item_id") != likely)  # stable: the rest keep their order
    return replace(res, question={**q, "options": options}, note=STOCK_NOTE)


def _question(lines: list[Line], combos: list[tuple[str, ...]], cat: Catalogue = SEED) -> dict:
    """Pick the first line whose choice differs across the remaining combinations."""
    for i, ln in enumerate(lines):
        opts = sorted({c[i] for c in combos})
        if len(opts) > 1:
            return {"kind": "pack", "line": i, "heard": ln.heard, "qty": ln.qty,
                    "options": [{"item_id": o, "label": cat.by_id[o].label, "price": cat.by_id[o].price}
                                for o in opts]}
    return {"kind": "pack", "line": 0, "heard": lines[0].heard, "qty": lines[0].qty, "options": []}


def apply_answer(lines: list[Line], line_index: int, item_id: str) -> list[Line]:
    """The owner's tap pins one line to one pack."""
    out = [Line(ln.qty, list(ln.candidates), ln.heard, source=ln.source, group=ln.group, utterance=ln.utterance)
           for ln in lines]
    out[line_index].candidates = [item_id]
    return out
