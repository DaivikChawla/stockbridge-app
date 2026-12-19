"""How often two customers' words fit a payment more than one way, for a given catalogue (p69).

Two customers each take 1 to 3 different items (sometimes 2 of one), say them before paying, and pay one after the
other. For the first payment we ask the real checksum (`reconcile_pool`) over the pooled words, with each item said
on its own (the worst case: no pause or sentence tells the customers apart):
- clean: one reading, the right items (saved, or a one-tap pack choice or confirm on the right items)
- wrong_confirm: one reading, but of the wrong items (the owner would have to say no)
- tie: more than one set of items fits (baskets to tap after p69; a flag before)

A family name ("good day") stands for every pack of that family, as the counter hears it.

Usage: python -m evals.catalogue_clash [--n 4000] [--seed 7]
"""
from __future__ import annotations

import argparse
import random
from types import SimpleNamespace

from capture import checksum
from capture.capture import Line
from capture.catalogue import from_rows

# (id, family, MRP in rupees). Families share a spoken name, so their packs are candidates for each other.
MAIN_18 = [
    ("parle_g_10", "parle", 10), ("parle_g_50", "parle", 50), ("goodday_10", "goodday", 10),
    ("goodday_20", "goodday", 20), ("surf_10", "surf", 10), ("surf_20", "surf", 20), ("maggi_14", "maggi", 14),
    ("maggi_56", "maggi", 56), ("horlicks_500", "horlicks", 250), ("bournvita_500", "bournvita", 245),
    ("bread_400", "bread", 40), ("tata_salt_1kg", "salt", 28), ("dettol_75", "dettol", 45),
    ("colgate_100", "colgate", 55), ("lays_10", "lays", 10), ("kurkure_10", "kurkure", 10),
    ("dairymilk_10", "dairymilk", 10), ("kissan_jam_200", "jam", 95),
]

# Real MRPs read from store listings on 19 Dec 2026 (sources in docs/catalogue-mrp.md).
REAL = [
    ("goodday_10", "goodday", 10), ("goodday_40", "goodday", 40),
    ("maggi_15", "maggi", 15), ("maggi_60", "maggi", 60),
    ("vim_10", "vim", 10), ("vim_30", "vim", 30),
    ("surf_10", "surf", 10), ("surf_64", "surf", 64),
    ("kurkure_20", "kurkure", 20), ("lays_10", "lays", 10),
    ("amul_taaza_500", "doodh", 27), ("tata_salt_1kg", "salt", 32), ("parachute_100", "parachute", 36),
    ("dettol_75", "dettol", 40), ("lifebuoy_125", "lifebuoy", 42), ("bread_400", "bread", 45),
    ("tata_tea_100", "chai", 45), ("md_dahi_400", "dahi", 50), ("haldiram_bhujia_200", "bhujia", 60),
    ("amul_butter_100", "butter", 66), ("kissan_jam_200", "jam", 90), ("mdh_chana_100", "chana masala", 92),
    ("everest_garam_100", "garam masala", 115), ("india_gate_1kg", "chawal", 167), ("fortune_soya_1l", "tel", 190),
    ("toor_dal_1kg", "dal", 199), ("harpic_1l", "harpic", 245), ("horlicks_500", "horlicks", 259),
    ("aashirvaad_5kg", "atta", 306), ("dairymilk_10", "dairymilk", 10), ("parle_g_10", "parle", 10),
]


# Live demo (p70): today's 18 (the demo's stock story uses them) at real MRPs where checked, plus 13 more items whose
# MRPs were checked. Seven Rs 10 packs remain, as at a real counter.
LIVE_31 = [
    ("parle_g_10", "parle", 10), ("parle_g_50", "parle", 50), ("goodday_10", "goodday", 10),
    ("goodday_20", "goodday", 20), ("surf_10", "surf", 10), ("surf_20", "surf", 20), ("maggi_14", "maggi", 15),
    ("maggi_56", "maggi", 60), ("horlicks_500", "horlicks", 259), ("bournvita_500", "bournvita", 245),
    ("bread_400", "bread", 45), ("tata_salt_1kg", "salt", 32), ("dettol_75", "dettol", 40),
    ("colgate_100", "colgate", 73), ("lays_10", "lays", 10), ("kurkure_10", "kurkure", 10),
    ("dairymilk_10", "dairymilk", 10), ("kissan_jam_200", "jam", 90),
    ("amul_butter_100", "butter", 66), ("amul_taaza_500", "doodh", 27), ("md_dahi_400", "dahi", 50),
    ("aashirvaad_atta_5kg", "atta", 306), ("fortune_soya_1l", "tel", 190), ("tata_sampann_toor_1kg", "dal", 199),
    ("india_gate_basmati_1kg", "chawal", 167), ("everest_garam_masala_100", "garam masala", 115),
    ("mdh_chana_masala_100", "chana masala", 92), ("haldiram_bhujia_200", "bhujia", 60),
    ("parachute_100", "parachute", 36), ("vim_bar_10", "vim", 10), ("harpic_500", "harpic", 120),
]


def catalogue(items):
    rows = [SimpleNamespace(id=i, name=i, pack="", mrp_paise=p * 100, aliases=(f,), local_names={}, active=True)
            for i, f, p in items]
    fam: dict[str, list[str]] = {}
    for i, f, _ in items:
        fam.setdefault(f, []).append(i)
    return from_rows(rows), {i: fam[f] for i, f, _ in items}


def run(items, n: int, seed: int, *, sentence: bool = False, weighted: bool = True) -> dict:
    """`sentence`: each customer says their items in one sentence (the usual case) instead of one at a time.
    `weighted`: cheap items are bought more often (weight 1/sqrt(MRP)), as at a real counter."""
    cat, cands = catalogue(items)
    rng = random.Random(seed)
    ids = [i for i, _, _ in items]
    weights = [1 / (p ** 0.5) for _, _, p in items]
    out = {"clean": 0, "wrong_confirm": 0, "tie": 0}
    for _ in range(n):
        picks: list[str] = []
        want = rng.randint(2, 6)
        while len(picks) < want:
            i = rng.choices(ids, weights)[0] if weighted else rng.choice(ids)
            if i not in picks:
                picks.append(i)
        k = rng.randint(1, len(picks) - 1)
        lines = [Line(rng.choice([1, 1, 1, 2]), list(cands[i]), i,
                      utterance=("c1" if j < k else "c2") if sentence else f"u{j}") for j, i in enumerate(picks)]
        paid = sum(cat.by_id[i].price * ln.qty for i, ln in zip(picks[:k], lines[:k]))
        res = checksum.reconcile_pool(lines, paid, catalogue=cat)
        kind = (res.question or {}).get("kind")
        if res.status == "mismatch" or kind == "split":
            out["tie"] += 1
        elif res.used is not None and sorted(res.used) != list(range(k)):
            out["wrong_confirm"] += 1
        else:
            out["clean"] += 1
    return {**out, "items": len(items), "tie_rate": round(out["tie"] / n, 3),
            "wrong_rate": round(out["wrong_confirm"] / n, 3)}


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--n", type=int, default=4000)
    ap.add_argument("--seed", type=int, default=7)
    a = ap.parse_args()
    sets = {"main 18 (today)": MAIN_18, "real 18": REAL[:18], "real 24": REAL[:24], "real 31": REAL, "live demo 31 (p70)": LIVE_31,
            "real 28 (three Rs 10 singles out)": [x for x in REAL
                                                  if x[0] not in ("lays_10", "dairymilk_10", "parle_g_10")]}
    for name, items in sets.items():
        one = run(items, a.n, a.seed)
        said = run(items, a.n, a.seed, sentence=True)
        print(f"{name}: items {one['items']}, ties one-by-one {one['tie_rate']:.1%}, "
              f"ties one sentence each {said['tie_rate']:.1%}, wrong single reading {one['wrong_rate']:.1%}")


if __name__ == "__main__":
    main()
