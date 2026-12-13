"""Evaluate sale capture + the amount checksum on synthetic counter conversations.

Generates N noisy, code-mixed transcripts with known answers (seeded), runs the parser and
the checksum, and simulates the owner answering any one-tap question correctly.

Reports:
- saved automatically and correct
- saved silently WRONG (the number that must stay near zero)
- needed one tap / flagged as not adding up
- item-level precision, recall, F1 of the final bills
- the same bills WITHOUT the checksum (always take the parser's first candidate pack), as a baseline

Parsers:
- "rules": the deterministic rule parser alone;
- "combined": the app's parser since task 34a, the rule parser's lines plus what the NIM model (constrained to
  catalogue ids, `STOCKBRIDGE_MODEL`) adds (`capture.parse_answered`);
- "llm_first": the app before task 34a, the model's lines when it answers, the rules only when it does not. Kept as
  the comparison, on the same model answers.
LLM answers are cached on disk (`evals/cache.py`), so only the first run calls the API. An answer that took longer
than the production timeout (`LLM_TIMEOUT_S`, 4 s since task 36) counts as no answer, as in the app.

Scope: the 18-item seed catalogue and `checksum.reconcile` (one utterance per sale), kept so the numbers stay
comparable across prompts. `eval_speech.py` uses the full 44-item catalogue and the production `reconcile_pool`.

Leakage, stated plainly: the sentences are built from the same aliases both parsers are given, so this measures
parsing plus the checksum on in-vocabulary words, not speech recognition. `eval_speech.py` measures recognition.

English (task 36, the finale demo is in English): `--lang en` builds the conversations from English counter
phrasing instead: articles ("a packet of Lays"), "a couple of", counts after the item ("Lays, five packets",
"Maggi times three"), "packets of", spoken prices ("the 10 rupee Good Day", "Rs 20"), plural and joined names
("Maggis", "parleg"), and the homophone traps "to", "too" and "for" in the chatter. Same leakage caveat: the forms are
the ones the parser was written for, so this checks they hold together, not how people really talk.

Usage: python -m evals.eval_capture [--n 300] [--seed 7] [--parser rules|combined|llm_first] [--lang mixed|en]
"""
from __future__ import annotations

import argparse
import datetime as dt
import json
import random
from collections import Counter
from collections.abc import Iterator
from contextlib import contextmanager
from pathlib import Path

from app.config import get_settings
from app.seed.catalogue import BY_ID, ITEMS
from capture import capture, checksum
from evals.cache import Store, key, percentile
from speech import llm

NUM_WORDS = {1: ["ek", "1", ""], 2: ["do", "2"], 3: ["teen", "3"], 4: ["char", "4"], 5: ["paanch", "5"]}
PREFIX = ["", "bhaiya ", "boss ", "uncle ", "bhai sahab ", "sun na "]
JOIN = [" ", " aur ", " and ", ", ", " fir "]
SUFFIX = ["", " dena", " de do", " dedo ji", " please", " jaldi"]
NOISE = ["haan ji haan", "breaking news aaj ka mausam", "kitne hue", "change hai?", "arre suno"]
SELLABLE = [it for it in ITEMS if it.id != "bread_400"]


def make_sale(rng: random.Random) -> tuple[str, list[tuple[str, int]], int | None]:
    n_items = rng.choice([1, 1, 2, 2, 2, 3])
    items = rng.sample(SELLABLE, n_items)
    truth, parts = [], []
    for it in items:
        q = rng.choice([1, 1, 1, 2, 2, 3, 4, 5])
        alias = rng.choice(it.aliases)
        if rng.random() < 0.08 and len(alias) > 4:  # mis-heard word: one letter dropped
            k = rng.randrange(1, len(alias) - 1)
            alias = alias[:k] + alias[k + 1:]
        qw = rng.choice(NUM_WORDS[q])
        parts.append((qw + " " + alias).strip())
        if rng.random() < 0.15:
            parts.append(rng.choice(NOISE))
        truth.append((it.id, q))
    text = rng.choice(PREFIX) + rng.choice(JOIN).join(parts) + rng.choice(SUFFIX)
    paid = None if rng.random() < 0.2 else sum(BY_ID[i].price * q for i, q in truth)
    return text, truth, paid


# English names as people say them (and as speech engines write them), per item.
EN_NAMES = {
    "parle_g": ["Parle-G", "Parle G", "parleg", "Parle G biscuit"], "goodday": ["Good Day", "goodday", "Good Day biscuit"],
    "surf": ["Surf Excel", "Surf"], "maggi": ["Maggi", "Maggi noodles", "Maggie"], "horlicks": ["Horlicks"],
    "bournvita": ["Bournvita"], "tata_salt": ["Tata Salt", "salt"], "dettol": ["Dettol soap", "Dettol"],
    "colgate": ["Colgate", "Colgate paste"], "lays": ["Lays", "Lay's", "Lays chips"], "kurkure": ["Kurkure"],
    "dairymilk": ["Dairy Milk", "Dairy Milk chocolate"], "kissan": ["Kissan jam", "jam"],
}
EN_WORDS = {1: ["one", "1"], 2: ["two", "2"], 3: ["three", "3"], 4: ["four", "4"], 5: ["five", "5"]}
EN_PREFIX = ["", "can I get ", "I want ", "give me ", "hi, ", "I'd like ", "I want to buy ", "please give me "]
EN_JOIN = [" and ", ", ", " and also ", " plus "]
EN_SUFFIX = ["", " please", " that's it", " that's all", " thanks", " for me"]
EN_NOISE = ["how much is it", "one second", "that's too much", "is it fresh", "I want to check"]


def _family(item_id: str) -> str:
    return next(k for k in EN_NAMES if item_id.startswith(k))


def _siblings(item_id: str) -> list:
    return [it for it in SELLABLE if _family(it.id) == _family(item_id)]


def make_sale_en(rng: random.Random) -> tuple[str, list[tuple[str, int]], int | None]:
    """One English counter order with its true items (seeded)."""
    items = rng.sample(SELLABLE, rng.choice([1, 1, 2, 2, 2, 3]))
    truth, parts = [], []
    for it in items:
        q = rng.choice([1, 1, 1, 2, 2, 3, 4, 5])
        name = rng.choice(EN_NAMES[_family(it.id)])
        if rng.random() < 0.06 and len(name) > 4:  # mis-heard word: one letter dropped
            k = rng.randrange(1, len(name) - 1)
            name = name[:k] + name[k + 1:]
        # A spoken price where the item has packs at other prices ("the 20 rupee Good Day").
        if len(_siblings(it.id)) > 1 and rng.random() < 0.3:
            name = rng.choice([f"{it.price} rupee {name}", f"Rs {it.price} {name}", f"₹{it.price} {name}"])
        qw = rng.choice(EN_WORDS[q])
        forms = [f"{qw} {name}", f"{qw} packets of {name}", f"{name}, {qw} packets", f"{name} {qw}",
                 f"{name} times {qw}"]
        if q == 1:
            forms += [f"a {name}", f"a packet of {name}", name]
        if q == 2:
            forms += [f"a couple of {name}"]
        parts.append(rng.choice(forms))
        if rng.random() < 0.15:
            parts.append(rng.choice(EN_NOISE))
        truth.append((it.id, q))
    text = rng.choice(EN_PREFIX) + rng.choice(EN_JOIN).join(parts) + rng.choice(EN_SUFFIX)
    paid = None if rng.random() < 0.2 else sum(BY_ID[i].price * q for i, q in truth)
    return text, truth, paid


def bill_counter(bill: list[dict]) -> Counter:
    out: Counter = Counter()
    for b in bill:  # two rows can carry the same item: add them up
        out[b["item_id"]] += b["qty"]
    return out


# The last model call's latency as first measured (ms), and whether it missed the production deadline.
LAST: dict = {"ms": None, "late": False}


@contextmanager
def cached_llm(store: Store, timings: list[float]) -> Iterator[None]:
    """Route the parser's model calls through the disk cache and record each call's latency.

    Production semantics: an answer that took longer than `LLM_TIMEOUT_S` (4 s since task 36) when it was first fetched counts
    as no answer, so the parser falls back to rules, as the app would. The eval itself waits up to 12 s for the
    answer so it can say how many were late.
    """
    real = llm.chat_json
    model = get_settings().stockbridge_model
    deadline_ms = get_settings().llm_timeout_s * 1000
    failed = store.failed  # not cached on disk; within one store a failure stays one, so every parser compared on
    # this store reads the same answers

    def chat_json(system: str, user: str, **kw):  # noqa: ANN202
        k = key("chat_json", model, system, user, kw.get("schema"))
        if k in failed:
            LAST["ms"], LAST["late"] = None, False
            return None
        v, ms, _ = store.fetch(k, lambda: real(system, user, **kw))
        if v is None:
            failed.add(k)
        LAST["ms"], LAST["late"] = ms, False
        if v is not None:
            timings.append(ms)
            if ms > deadline_ms:
                LAST["late"] = True
                return None
        return v

    llm.chat_json = chat_json  # type: ignore[assignment]
    try:
        yield
    finally:
        llm.chat_json = real  # type: ignore[assignment]


PARSERS = ("rules", "combined", "llm_first")


def run(n: int, seed: int, parser: str = "rules", store: Store | None = None, lang: str = "mixed") -> dict:
    """One parser over the seeded conversations. Pass the same `store` to compare parsers on the same answers."""
    assert parser in PARSERS, parser
    if parser == "rules":
        return _run(n, seed, parser, lang)
    timings: list[float] = []
    store = store or Store("nim_capture")
    misses = store.misses
    with cached_llm(store, timings):
        out = _run(n, seed, parser, lang)
    limit_ms = get_settings().llm_timeout_s * 1000
    out["llm_model"] = get_settings().stockbridge_model
    out["llm_answers"] = len(timings)
    out["llm_latency_ms_p50"] = percentile(timings, 50)
    out["llm_latency_ms_p95"] = percentile(timings, 95)
    out["llm_over_production_timeout"] = sum(1 for t in timings if t > limit_ms)
    out["llm_live_calls_this_run"] = store.misses - misses
    out["measured_at"] = dt.datetime.now(dt.UTC).replace(microsecond=0).isoformat()
    return out


def parse_as(parser: str, text: str) -> tuple[list[capture.Line], bool]:
    """(lines, whether the model answered) the way `parser` reads `text`."""
    if parser == "rules":
        return capture.rule_parse(text), False
    if parser == "combined":
        lines, _, answered = capture.parse_answered(text, True)
        return lines, answered
    got = capture.llm_parse(text)  # llm_first: the app before task 34a
    return (got or capture.rule_parse(text)), got is not None


def _run(n: int, seed: int, parser: str, lang: str = "mixed") -> dict:
    rng = random.Random(seed)
    make = make_sale_en if lang == "en" else make_sale
    stats = Counter()
    tp = fp = fn = 0
    base_wrong = 0
    examples = []
    for _ in range(n):
        text, truth, paid = make(rng)
        t = Counter(dict(truth))
        lines, answered = parse_as(parser, text)
        stats["model_answered"] += answered
        stats["model_lines"] += sum(1 for ln in lines if ln.source == "llm")
        # Baseline: no checksum, take this parser's first candidate pack for every line.
        first = Counter()
        for ln in lines:
            first[ln.candidates[0]] += ln.qty
        if paid is not None and first and first != t:  # an empty parse saves nothing, so it is not a wrong bill
            base_wrong += 1
        res = checksum.reconcile(lines, paid)
        taps = 0
        # Simulate the owner: answer each question with the true pack, at most 3 taps.
        while res.status == "ask" and res.question and res.question["options"] and taps < 3:
            opts = [o["item_id"] for o in res.question["options"]]
            pick = next((o for o in opts if o in t), None)
            if pick is None:  # the owner sees none of the options is right: they fix the bill by hand
                break
            lines = checksum.apply_answer(lines, res.question["line"], pick)
            res = checksum.reconcile(lines, paid)
            taps += 1
        final = bill_counter(res.bill)
        correct = final == t
        if paid is None:
            stats["cash"] += 1
        if res.status == "match" and taps == 0:
            stats["auto_correct" if correct else "silent_wrong"] += 1
        elif res.status == "match":
            stats["one_tap_correct" if correct else "tap_wrong"] += 1
        elif res.status == "cash_confirm":
            stats["cash_confirm_correct" if correct else "cash_confirm_wrong"] += 1
        else:
            stats["flagged_" + res.status] += 1
            stats["cash_flagged" if paid is None else "upi_flagged"] += 1
        if res.status in ("match", "cash_confirm"):
            for k in set(final) | set(t):
                tp += min(final[k], t[k])
                fp += max(0, final[k] - t[k])
                fn += max(0, t[k] - final[k])
        else:  # flagged: nothing saved; everything still needs the owner
            fn += sum(t.values())
        if len(examples) < 8:
            examples.append({"heard": text, "paid": paid, "status": res.status, "taps": taps, "correct": correct})
    upi = n - stats["cash"]
    prec = tp / (tp + fp) if tp + fp else 0
    rec = tp / (tp + fn) if tp + fn else 0
    out = {
        "n": n, "seed": seed, "parser": parser, "lang": lang, "upi_sales": upi, "cash_sales": stats["cash"],
        "auto_saved_correct": stats["auto_correct"], "saved_after_one_tap": stats["one_tap_correct"],
        "saved_silently_wrong": stats["silent_wrong"],
        "saved_wrong_after_tap": stats["tap_wrong"],
        "flagged_for_owner": stats["upi_flagged"],
        "cash_nothing_heard": stats["cash_flagged"],
        "cash_confirmed_correct": stats["cash_confirm_correct"], "cash_confirmed_wrong": stats["cash_confirm_wrong"],
        "item_precision": round(prec, 3), "item_recall": round(rec, 3),
        "item_f1": round(2 * prec * rec / (prec + rec), 3) if prec + rec else 0,
        "baseline_no_checksum_wrong_bills_upi": base_wrong,
        "model_did_not_answer": n - stats["model_answered"] if parser != "rules" else 0,
        "lines_decided_by_model": stats["model_lines"],
        "examples": examples,
    }
    return out


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--n", type=int, default=300)
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--parser", choices=PARSERS, default="rules",
                    help="combined and llm_first call the NVIDIA NIM model (needs NVIDIA_API_KEY)")
    ap.add_argument("--lang", choices=("mixed", "en"), default="mixed",
                    help="mixed: Hindi-English code-mix (the published numbers); en: English counter phrasing")
    a = ap.parse_args()
    res = run(a.n, a.seed, a.parser, lang=a.lang)
    Path("evals/results").mkdir(parents=True, exist_ok=True)
    suffix = "_en" if a.lang == "en" else ""
    Path(f"evals/results/capture_{res['parser']}{suffix}.json").write_text(json.dumps(res, indent=2,
                                                                                     ensure_ascii=False))
    print(json.dumps({k: v for k, v in res.items() if k != "examples"}, indent=2))
