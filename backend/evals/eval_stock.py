"""How much does the shop's own stock cut the owner's taps? (p66, `checksum.with_stock`)

Same 300 seeded conversations, rule parser and `checksum.reconcile` as `eval_capture.py` (the published capture
numbers). For each sale we make up what the shop's records say it stocks, because the eval has no real shop:

- every item in the true basket, plus each other catalogue pack with probability `p` (how full the shop's range is);
- then each true item is missing from the records with probability `q` (records behind a delivery).

The owner answers questions as in `eval_capture.py`. Reported per (p, q): one-tap questions asked, bills saved with
no tap, and bills saved wrong without a question (must stay 0). With p = 1 (the shop stocks every pack) nothing can
change: that's the honest upper bound on how little this helps a fully stocked shop.

The published conversations turn out to hold no pack ties at all (every UPI bill fits one way or none, so
`saved_after_one_tap` is 0 there), so the stock filter can't change them. `ties()` therefore builds its own set: random
baskets of 1 to 3 packs from the families sold in two sizes (Good Day, Surf, Parle-G, Maggi), each line heard without
its size, kept only when the amount fits more than one basket. Same stock model. Stock only reorders the owner's
choice (it never saves a bill), so the tie study reports how often the right pack is the first option.

An earlier version let stock settle a tie on its own. On these ties it saved 19 of 200 bills wrong when a tenth of
the true items were missing from the records (p 0.8, q 0.1), so stock now orders the choice and never decides it.

Usage: python -m evals.eval_stock [--n 300] [--seed 7]
"""
from __future__ import annotations

import argparse
import json
import random
from collections import Counter
from pathlib import Path

from app.seed.catalogue import ITEMS
from capture import capture, checksum
from capture.capture import Line
from evals.eval_capture import bill_counter, make_sale

ALL = [i["id"] if isinstance(i, dict) else i.id for i in ITEMS]
GRID = [(1.0, 0.0), (0.8, 0.0), (0.5, 0.0), (0.8, 0.1), (0.5, 0.1)]


def study(n: int, seed: int, p: float, q: float) -> dict:
    rng = random.Random(seed)
    srng = random.Random(seed * 1000 + int(p * 100) * 10 + int(q * 100))
    out = Counter()
    for _ in range(n):
        text, truth, paid = make_sale(rng)
        if paid is None:
            continue
        t = Counter(dict(truth))
        stocked = {i for i in ALL if i in t or srng.random() < p}
        stocked -= {i for i in t if srng.random() < q}
        lines = capture.rule_parse(text)
        for use_stock in (False, True):
            ls = list(lines)
            res = checksum.reconcile(ls, paid)
            if use_stock:
                res = checksum.with_stock(res, ls, stocked, lambda nl: checksum.reconcile(nl, paid))
            taps = 0
            while res.status == "ask" and res.question and res.question["options"] and taps < 3:
                opts = [o["item_id"] for o in res.question["options"]]
                pick = next((o for o in opts if o in t), None)
                if pick is None:
                    break
                ls = checksum.apply_answer(ls, res.question["line"], pick)
                res = checksum.reconcile(ls, paid)
                taps += 1
            tag = "stock" if use_stock else "base"
            out[f"{tag}_upi"] += 1
            out[f"{tag}_taps"] += taps
            out[f"{tag}_asked"] += taps > 0
            correct = bill_counter(res.bill) == t
            if res.status == "match" and taps == 0:
                out[f"{tag}_auto_correct" if correct else f"{tag}_silent_wrong"] += 1
    return {"p_other_packs_stocked": p, "q_true_item_missing_from_records": q, "upi_sales": out["base_upi"],
            "asked_without_stock": out["base_asked"], "asked_with_stock": out["stock_asked"],
            "taps_without_stock": out["base_taps"], "taps_with_stock": out["stock_taps"],
            "auto_correct_without_stock": out["base_auto_correct"], "auto_correct_with_stock": out["stock_auto_correct"],
            "silent_wrong_without_stock": out["base_silent_wrong"], "silent_wrong_with_stock": out["stock_silent_wrong"]}


FAMILIES = [["goodday_10", "goodday_20"], ["surf_10", "surf_20"], ["parle_g_10", "parle_g_50"], ["maggi_14", "maggi_56"]]
PRICE = {i: checksum.SEED.by_id[i].price for fam in FAMILIES for i in fam}


def tie_cases(n: int, seed: int) -> list[tuple[list[Line], Counter, int]]:
    """Baskets whose amount fits more than one choice of pack sizes."""
    rng = random.Random(seed)
    cases = []
    while len(cases) < n:
        fams = rng.sample(FAMILIES, rng.randint(1, 3))
        truth = Counter({rng.choice(f): rng.randint(1, 3) for f in fams})
        lines = [Line(qty=q, candidates=next(f for f in FAMILIES if i in f), heard=i.split("_")[0]) for i, q in truth.items()]
        paid = sum(PRICE[i] * q for i, q in truth.items())
        if checksum.reconcile(lines, paid).status == "ask":
            cases.append((lines, truth, paid))
    return cases


def tie_study(n: int, seed: int, p: float, q: float) -> dict:
    """Is the right pack the first option the owner sees? Stock only reorders the choice; nothing is saved by it."""
    srng = random.Random(seed * 7 + int(p * 100) * 10 + int(q * 100))
    out = Counter()
    for lines, t, paid in tie_cases(n, seed):
        stocked = {i for i in ALL if i in t or srng.random() < p}
        stocked -= {i for i in t if srng.random() < q}
        res = checksum.reconcile(lines, paid)
        got = checksum.with_stock(res, lines, stocked, lambda nl: checksum.reconcile(nl, paid))
        out["saved_without_a_tap"] += got.status == "match"
        out["right_first_without_stock"] += res.question["options"][0]["item_id"] in t
        out["right_first_with_stock"] += got.question["options"][0]["item_id"] in t
        out["reordered"] += got is not res
    return {"p_other_packs_stocked": p, "q_true_item_missing_from_records": q, "tied_sales": n,
            "right_pack_first_without_stock": out["right_first_without_stock"],
            "right_pack_first_with_stock": out["right_first_with_stock"],
            "choices_reordered": out["reordered"], "saved_without_a_tap": out["saved_without_a_tap"]}


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--n", type=int, default=300)
    ap.add_argument("--seed", type=int, default=7)
    a = ap.parse_args()
    rows = [study(a.n, a.seed, p, q) for p, q in GRID]
    tie_rows = [tie_study(200, a.seed, p, q) for p, q in GRID]
    res = {"label": "Synthetic conversations; the shop's stock records are made up per sale (see the docstring).",
           "n": a.n, "seed": a.seed, "rows": rows, "ties": tie_rows}
    Path("evals/results").mkdir(parents=True, exist_ok=True)
    Path("evals/results/capture_stock.json").write_text(json.dumps(res, indent=2))
    for r in rows:
        print(f"p={r['p_other_packs_stocked']:.1f} q={r['q_true_item_missing_from_records']:.1f}  asked "
              f"{r['asked_without_stock']}->{r['asked_with_stock']} of {r['upi_sales']}  silent wrong "
              f"{r['silent_wrong_without_stock']}->{r['silent_wrong_with_stock']}")
    for r in tie_rows:
        print(f"ties p={r['p_other_packs_stocked']:.1f} q={r['q_true_item_missing_from_records']:.1f}  right pack first "
              f"{r['right_pack_first_without_stock']}->{r['right_pack_first_with_stock']} of {r['tied_sales']}, "
              f"reordered {r['choices_reordered']}, saved without a tap {r['saved_without_a_tap']}")
