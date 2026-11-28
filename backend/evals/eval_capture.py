"""Evaluate sale capture + the amount checksum on synthetic counter conversations.

Generates N noisy, code-mixed transcripts with known answers (seeded), runs the parser and
the checksum, and simulates the owner answering any one-tap question correctly.

Reports:
- saved automatically and correct
- saved silently WRONG (the number that must stay near zero)
- needed one tap / flagged as not adding up
- item-level precision, recall, F1 of the final bills
- the same bills WITHOUT the checksum (always take the parser's first candidate pack), as a baseline

Parsers: "rules" (deterministic) or "llm" (the NIM model constrained to catalogue ids, `STOCKBRIDGE_MODEL`).
LLM answers are cached on disk (`evals/cache.py`), so only the first run calls the API. An answer that took longer
than the production timeout (`LLM_TIMEOUT_S`, 2 s) counts as no answer and the rule parser is used, as in the app.

Scope: the 18-item seed catalogue and `checksum.reconcile` (one utterance per sale), kept so the numbers stay
comparable across prompts. `eval_speech.py` uses the full 44-item catalogue and the production `reconcile_pool`.

Leakage, stated plainly: the sentences are built from the same aliases both parsers are given, so this measures
parsing plus the checksum on in-vocabulary words, not speech recognition. `eval_speech.py` measures recognition.

Usage: python -m evals.eval_capture [--n 300] [--seed 7] [--llm]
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
PREFIX = ["", "bhaiya ", "veerji ", "uncle ", "bhai sahab ", "sun na "]
JOIN = [" ", " aur ", " te ", ", ", " fir "]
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


def bill_counter(bill: list[dict]) -> Counter:
    return Counter({b["item_id"]: b["qty"] for b in bill})


# The last model call's latency as first measured (ms), and whether it missed the production deadline.
LAST: dict = {"ms": None, "late": False}


@contextmanager
def cached_llm(store: Store, timings: list[float]) -> Iterator[None]:
    """Route the parser's model calls through the disk cache and record each call's latency.

    Production semantics: an answer that took longer than `LLM_TIMEOUT_S` (2 s) when it was first fetched counts
    as no answer, so the parser falls back to rules, as the app would. The eval itself waits up to 12 s for the
    answer so it can say how many were late.
    """
    real = llm.chat_json
    model = get_settings().stockbridge_model
    deadline_ms = get_settings().llm_timeout_s * 1000

    def chat_json(system: str, user: str, **kw):  # noqa: ANN202
        k = key("chat_json", model, system, user, kw.get("schema"))
        v, ms, _ = store.fetch(k, lambda: real(system, user, **kw))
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


def run(n: int, seed: int, use_llm: bool) -> dict:
    timings: list[float] = []
    store = Store("nim_capture")
    if use_llm:
        with cached_llm(store, timings):
            out = _run(n, seed, True)
        limit_ms = get_settings().llm_timeout_s * 1000
        out["llm_model"] = get_settings().stockbridge_model
        out["llm_answers"] = len(timings)
        out["llm_latency_ms_p50"] = percentile(timings, 50)
        out["llm_latency_ms_p95"] = percentile(timings, 95)
        out["llm_over_production_timeout"] = sum(1 for t in timings if t > limit_ms)
        out["llm_live_calls_this_run"] = store.misses
        out["measured_at"] = dt.datetime.now(dt.UTC).replace(microsecond=0).isoformat()
        return out
    return _run(n, seed, False)


def _run(n: int, seed: int, use_llm: bool) -> dict:
    rng = random.Random(seed)
    stats = Counter()
    tp = fp = fn = 0
    base_wrong = 0
    examples = []
    for _ in range(n):
        text, truth, paid = make_sale(rng)
        t = Counter(dict(truth))
        lines, parser = capture.parse(text, use_llm=use_llm)
        stats[f"parser_{parser}"] += 1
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
        "n": n, "seed": seed, "parser": "llm" if use_llm else "rules", "upi_sales": upi, "cash_sales": stats["cash"],
        "auto_saved_correct": stats["auto_correct"], "saved_after_one_tap": stats["one_tap_correct"],
        "saved_silently_wrong": stats["silent_wrong"],
        "saved_wrong_after_tap": stats["tap_wrong"],
        "flagged_for_owner": stats["upi_flagged"],
        "cash_nothing_heard": stats["cash_flagged"],
        "cash_confirmed_correct": stats["cash_confirm_correct"], "cash_confirmed_wrong": stats["cash_confirm_wrong"],
        "item_precision": round(prec, 3), "item_recall": round(rec, 3),
        "item_f1": round(2 * prec * rec / (prec + rec), 3) if prec + rec else 0,
        "baseline_no_checksum_wrong_bills_upi": base_wrong,
        "parser_fallbacks_to_rules": stats["parser_rules"] if use_llm else 0,
        "examples": examples,
    }
    return out


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--n", type=int, default=300)
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--llm", action="store_true", help="use the NVIDIA NIM parser (needs NVIDIA_API_KEY)")
    a = ap.parse_args()
    res = run(a.n, a.seed, a.llm)
    Path("evals/results").mkdir(parents=True, exist_ok=True)
    Path(f"evals/results/capture_{res['parser']}.json").write_text(json.dumps(res, indent=2, ensure_ascii=False))
    print(json.dumps({k: v for k, v in res.items() if k != "examples"}, indent=2))
