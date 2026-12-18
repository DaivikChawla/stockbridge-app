"""One command for every eval: `uv run python -m evals.report` (from backend/).

Writes, in evals/results/:
- capture_rules.json, capture_combined.json, capture_llm_first.json: synthetic capture eval (300 seeded
  conversations): the rule parser, the app's parser (rules plus what the model adds, task 34a) and the app's parser
  before task 34a (model first), the last two on the same model answers. capture_llm_before_34a.json is the model-first
  result of 5 Dec (older prompt), kept as it was measured;
- script_text.json: the parsers on the 30 clip-script lines as text (the parser's ceiling, no speech);
- speech_results.json: the team-recorded clips (or a "pending" note when there are none);
- backtest.json: the synthetic 40-shop, 90-day, 5-seed backtest;
- backtest_calibrated.json is not run here (about 30 minutes): `python -m evals.backtest --world calibrated ...`
  writes it and the report reads it;
- REPORT.md: the summary, every number labelled with where it came from;
- evals.json: what the dashboard's Impact and Evals page reads (prompt 29).

Live calls: the LLM parser runs only with NVIDIA_API_KEY, the speech eval calls Sarvam only with SARVAM_API_KEY and
SPEECH_CLIPS_DIR, and both cache every answer in backend/.cache/evals/, so a re-run makes no new calls.
Without a key, the last committed result for that part is kept and the report says so.

Options:
  --only speech   refresh the speech parts only; keep the committed synthetic results
  --only backtest rebuild REPORT.md and evals.json from the saved results; runs nothing (after a new
                  `python -m evals.backtest --world calibrated ...` run)
  --no-llm        skip the LLM parser even with a key
  --offline       never call Sarvam (cached transcripts only)
  --out DIR       write somewhere else (CI smoke run)
"""
from __future__ import annotations

import argparse
import datetime as dt
import json
import subprocess
from pathlib import Path

from app.config import BACKEND, get_settings
from evals import backtest, eval_capture, eval_speech
from evals.cache import Store
from evals.eval_capture import cached_llm
from speech import llm

RESULTS = BACKEND / "evals" / "results"
SYN = "synthetic simulation"
MODEL_PARTS = (("capture_combined", "combined"), ("capture_llm_first", "llm_first"))
BEFORE = "capture_llm_before_34a.json"


def _load(path: Path) -> dict | None:
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def _save(out: Path, name: str, data: dict) -> None:
    (out / name).write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def _git_sha() -> str:
    try:
        return subprocess.run(["git", "rev-parse", "--short", "HEAD"], capture_output=True, text=True,
                              cwd=BACKEND, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def collect(out: Path, only_speech: bool, use_llm: bool, offline: bool) -> dict:
    """Run (or load) every part. Returns {"capture_rules", "capture_combined", "capture_llm_first",
    "capture_before", "script_text", "speech", "backtest"}."""
    out.mkdir(parents=True, exist_ok=True)
    have_llm = use_llm and llm.available()
    res: dict = {"capture_before": (_load(out / BEFORE) or _load(RESULTS / BEFORE)) if use_llm else None}
    if only_speech:
        for k, f in (("capture_rules", "capture_rules.json"), ("backtest", "backtest.json"),
                     *((k, f"{k}.json") for k, _ in MODEL_PARTS)):
            res[k] = _load(out / f) or _load(RESULTS / f)
        for k, _ in MODEL_PARTS:
            if res.get(k):  # reused, not re-measured: say so (and keep its original date)
                res[k]["kept_from_last_run"] = True
    else:
        print("capture eval, rule parser ...", flush=True)
        res["capture_rules"] = eval_capture.run(300, 7, "rules")
        _save(out, "capture_rules.json", res["capture_rules"])
        store = Store("nim_capture")  # one store: both parsers read the same model answers
        for k, parser in MODEL_PARTS:
            if have_llm:
                print(f"capture eval, {parser} parser (cached) ...", flush=True)
                res[k] = eval_capture.run(300, 7, parser, store)
                _save(out, f"{k}.json", res[k])
            else:
                # --no-llm: no model columns. No key: keep the last committed column, marked as such.
                res[k] = None if not use_llm else (_load(out / f"{k}.json") or _load(RESULTS / f"{k}.json"))
                if res[k]:
                    res[k]["kept_from_last_run"] = True
        print("backtest, 5 seeds ...", flush=True)
        res["backtest"] = backtest.main(5)
        _save(out, "backtest.json", res["backtest"])
    print("parser on the clip script text ...", flush=True)
    if have_llm:
        with cached_llm(Store("nim_capture"), []):
            res["script_text"] = eval_speech.script_text_eval(use_llm=True)
    else:
        res["script_text"] = eval_speech.script_text_eval(use_llm=False)
    _save(out, "script_text.json", res["script_text"])
    print("speech eval on team clips ...", flush=True)
    s = get_settings()
    folder = eval_speech.clips_dir()
    transcriber = None if offline or not s.sarvam_api_key else eval_speech.sarvam_transcriber(
        s.sarvam_api_key, s.sarvam_ws_url)
    if have_llm:
        with cached_llm(Store("nim_capture"), []):
            res["speech"] = eval_speech.run(folder, transcriber, use_llm=True)
    else:
        res["speech"] = eval_speech.run(folder, transcriber)
    if res["speech"]["status"] == "measured" and transcriber is None:
        res["speech"]["errors"].insert(0, "no Sarvam calls this run (offline or no SARVAM_API_KEY)")
    _save(out, "speech_results.json", res["speech"])
    return res


# ---------- REPORT.md ----------
def _n(v: object) -> str:
    if v is None:
        return "not measured"
    if isinstance(v, float):
        return f"{v:.3f}".rstrip("0").rstrip(".") if v < 10 else f"{v:,.0f}"
    if isinstance(v, int):
        return f"{v:,}"
    return str(v)


def _ms(v: float | None) -> str:
    return "not measured" if v is None else f"{v:,.0f} ms"


def capture_section(rules: dict, combined: dict | None, llm_first: dict | None = None,
                    before: dict | None = None) -> list[str]:
    upi = rules["upi_sales"]
    cols = [("Rule parser", rules)]
    if combined:
        cols.append(("**Rules + LLM additions (the app)**", combined))
    if llm_first:
        cols.append(("LLM first (the order before 13 Dec), new prompt", llm_first))
    if before and combined:  # the old column means something only beside a measured one
        cols.append((f"LLM first, older prompt ({before.get('measured_at', 'date unknown')[:10]})", before))
    rows = [
        ("UPI bills saved automatically, correct", "auto_saved_correct", f"/ {upi}"),
        ("UPI bills saved correct after one owner tap", "saved_after_one_tap", f"/ {upi}"),
        ("UPI bills saved **wrong without warning**", "saved_silently_wrong", f"/ {upi}"),
        ("UPI bills wrong after an owner tap", "saved_wrong_after_tap", f"/ {upi}"),
        ("UPI bills flagged for the owner (amount didn't add up, or nothing heard)", "flagged_for_owner",
         f"/ {upi}"),
        ("Same UPI bills **without** the checksum (parser's first guess): wrong", "baseline_no_checksum_wrong_bills_upi",
         f"/ {upi}"),
        ("Item precision", "item_precision", ""), ("Item recall", "item_recall", ""), ("Item F1", "item_f1", ""),
        ("Cash sales confirmed by the owner: correct / wrong / nothing heard", None, ""),
    ]
    out = [f"### Sale capture: {rules['n']} synthetic counter conversations ({SYN})", "",
           f"Seed {rules['seed']}: {upi} paid by UPI, {rules['cash_sales']} in cash. Romanised Hindi and English with "
           "filler words, background chatter and 8% of item words with a letter dropped. The sentences are built "
           "from the same names the parsers know, so this measures parsing and the "
           "checksum, **not speech recognition**. Every column has the amount checksum on, except the row that "
           "says without.", "",
           "| | " + " | ".join(c for c, _ in cols) + " |", "|---|" + "---|" * len(cols)]
    for label, k, suffix in rows:
        cells = []
        for _, r in cols:
            if k is None:
                cells.append(f"{r['cash_confirmed_correct']} / {r['cash_confirmed_wrong']} / "
                             f"{r.get('cash_nothing_heard', 0)}")
            else:
                cells.append(f"{_n(r.get(k))} {suffix}".strip())
        out.append(f"| {label} | " + " | ".join(cells) + " |")
    if not combined:
        return out + ["", "LLM parser: not run (no NVIDIA_API_KEY). No numbers claimed."]
    out += ["", f"Model: `{combined.get('llm_model')}` on NVIDIA NIM, JSON constrained to catalogue ids. "
            f"{combined.get('llm_answers')} answers; latency p50 {_ms(combined.get('llm_latency_ms_p50'))}, "
            f"p95 {_ms(combined.get('llm_latency_ms_p95'))} (measured on the first, uncached call). "
            f"{combined.get('llm_over_production_timeout')} answers took longer than the app's "
            f"{get_settings().llm_timeout_s:g} s timeout and count as no answer, as in the app; the model gave no "
            f"usable answer for {combined.get('model_did_not_answer')} of {combined['n']} conversations. "
            + ("The two \"LLM first\" and \"rules + LLM\" columns read the same model answers. "
               if llm_first else "")
            + f"In the app's parser the model decided {combined.get('lines_decided_by_model')} lines (an item the "
            "rules missed, or a count the rules didn't hear).", "",
            "What it shows: the rule parser decides first. Since 13 Dec (task 34a) the app keeps its lines and "
            "quantities and lets the model add items the rules missed; since 14 Dec (task 36) the model may also give "
            "a count the rules could not tie to an item, or correct one said after the item, but only a count the "
            f"customer said and never another item's. With the checksum, bills saved wrong without warning: {rules['saved_silently_wrong']} "
            f"(rules), {combined['saved_silently_wrong']} (the app)"
            + (f", {llm_first['saved_silently_wrong']} (LLM first)" if llm_first else "")
            + f" of {upi} UPI bills. Cash sales have no amount to check, so a wrong quantity there reaches the "
            "owner's confirm screen as a wrong bill; the owner must catch it."]
    kept = [c for c, r in cols[1:] if r.get("kept_from_last_run")]
    if kept:
        out += ["", f"_Kept from the last run with a key ({combined.get('measured_at', 'date unknown')}): "
                f"{', '.join(kept)}. No NVIDIA_API_KEY this run; later parser changes are not in them._"]
    if before and combined:
        out += ["", "_The older-prompt column is the committed result of that date, not re-run._"]
    return out


def english_section(rules: dict | None, combined: dict | None) -> list[str]:
    """The English-only slice (task 36: the finale is in English). Same scoring, English counter phrasing."""
    if not rules:
        return []
    upi = rules["upi_sales"]
    cols = [("Rule parser", rules)] + ([("**Rules + LLM (the app)**", combined)] if combined else [])
    rows = [("UPI bills saved correct (automatically + after one tap)", None),
            ("UPI bills saved **wrong without warning** (+ wrong after a tap)", "wrong"),
            ("UPI bills flagged for the owner", "flagged_for_owner"), ("Item F1", "item_f1"),
            ("Cash sales confirmed by the owner: correct / wrong", "cash")]
    out = [f"### Sale capture, English only: {rules['n']} synthetic counter conversations ({SYN})", "",
           f"Seed {rules['seed']}, `python -m evals.eval_capture --lang en`: {upi} paid by UPI. English counter "
           "phrasing (\"a couple of\", \"Maggi two\", \"the 20 rupee Good Day\", \"do you have\"), the same noise "
           "and dropped letters. Parsing and the checksum, not speech.", "",
           "| | " + " | ".join(c for c, _ in cols) + " |", "|---|" + "---|" * len(cols)]
    for label, k in rows:
        cells = []
        for _, r in cols:
            if k is None:
                cells.append(f"{r['auto_saved_correct']} + {r['saved_after_one_tap']} / {upi}")
            elif k == "wrong":
                cells.append(f"{r['saved_silently_wrong']} + {r['saved_wrong_after_tap']} / {upi}")
            elif k == "cash":
                cells.append(f"{r['cash_confirmed_correct']} / {r['cash_confirmed_wrong']}")
            else:
                cells.append(f"{_n(r.get(k))}" + (f" / {upi}" if k == "flagged_for_owner" else ""))
        out.append(f"| {label} | " + " | ".join(cells) + " |")
    if combined:
        at = combined.get("measured_at")
        ist = (dt.datetime.fromisoformat(at) + dt.timedelta(hours=5, minutes=30)).date().isoformat() if at else "?"
        out += ["", f"Model `{combined.get('llm_model')}`, measured {ist} (IST); "
                f"latency p50 {_ms(combined.get('llm_latency_ms_p50'))}, p95 {_ms(combined.get('llm_latency_ms_p95'))}; "
                f"{combined.get('llm_over_production_timeout')} answers over the app's "
                f"{get_settings().llm_timeout_s:g} s timeout."]
    return out + [""]


def script_section(st: dict) -> list[str]:
    parsers = st["parsers"]
    out = [f"### Parser ceiling on the {st['lines']} clip-script lines (team-written text, no speech)", "",
           "The parsers read the exact words of the 30 clip lines, as if speech recognition were perfect. The "
           "catalogue was **not** tuned to these lines (that would leak the test set), so this shows where the "
           "catalogue's names fall short before any audio is involved.", "",
           "| | " + " | ".join(parsers) + " |", "|---|" + "---|" * len(parsers)]
    rows = [("Bills saved correct, no tap", "saved_auto_correct"), ("Bills saved correct after a tap", "saved_after_taps_correct"),
            ("Bills saved **wrong without warning**", "saved_silently_wrong_with_checksum"),
            ("Flagged for the owner", "flagged_for_owner"), ("Parser only F1 (first guess, no amount)", "parser_only_f1"),
            ("End-to-end item F1", "item_f1")]
    for label, k in rows:
        out.append(f"| {label} | " + " | ".join(_n(parsers[p].get(k)) for p in parsers) + " |")
    langs = list(next(iter(parsers.values()))["by_language"])
    out += ["", "By language, bills saved correct (any taps) / lines:", ""]
    for lang in langs:
        cells = []
        for p, a in parsers.items():
            b = a["by_language"][lang]
            cells.append(f"{p} {b['saved_auto_correct'] + b['saved_after_taps_correct']}/{b['clips']}")
        out.append(f"- {lang}: " + ", ".join(cells))
    if "answered_by_llm" in parsers.get("combined", {}):
        out += ["", f"`combined` is the app's parser: the rule parser's lines plus what the model adds. The model "
                f"answered {parsers['combined']['answered_by_llm']} of {st['lines']} lines; on the others it went past "
                "the app's timeout or failed and the rules worked alone, as in the app."]
    out += ["", "What it shows: on Devanagari lines the rule parser misses names the catalogue doesn't list in that "
            "word order (\"सर्फ़ बड़ा\" is listed only as \"बड़ा सर्फ़\"). The fix is more names from field notes, not "
            "from these lines. A correction (\"ek... nahi, do\") is still added up, not replaced."]
    return out


def speech_section(sp: dict) -> list[str]:
    head = "### Real speech: team-recorded clips"
    if sp["status"] != "measured":
        out = [head, "", f"**{sp['note'].capitalize()}.** The clips are due on 4 Dec 2026 "
               "(`docs/field/recording_protocol.md`). Nothing is claimed until they are measured. To fill this in, "
               "see `backend/evals/README.md`."]
        if sp.get("skipped_files"):
            out += ["", f"Files in the folder that don't follow the naming rule: {len(sp['skipped_files'])}."]
        return out
    out = [head, "", f"**{sp['label'].capitalize()}.** Closed-catalogue, scripted orders read by the three of us; "
           f"not natural counter speech. Keyterms: {sp['keyterms']} names from the {sp['catalogue_items']}-item "
           "catalogue, as a shop with no sales history gets them (never the clip truth). On-device text available for "
           f"{sp['on_device_text_available']} of {sp['clips']} clips.", ""]
    systems = list(sp["systems"])
    out += ["| | " + " | ".join(f"`{s}`" for s in systems) + " |", "|---|" + "---|" * len(systems)]
    n = sp["clips"]
    rows = [("Clips scored (no transcript / errors)", None),
            ("Item-word error rate", "item_word_error_rate"),
            ("Parser only F1 (first guess, no amount)", "parser_only_f1"),
            ("End-to-end item precision", "item_precision"), ("End-to-end item recall", "item_recall"),
            ("End-to-end item F1", "item_f1"),
            ("Bills saved correct, no tap", "saved_auto_correct"),
            ("Bills saved correct after taps", "saved_after_taps_correct"),
            ("Bills saved **wrong without warning** (with checksum)", "saved_silently_wrong_with_checksum"),
            ("Bills that would be wrong **without** the checksum", "wrong_without_checksum"),
            ("Flagged for the owner", "flagged_for_owner"),
            ("Taps per saved sale", "taps_per_saved_sale"),
            ("Latency, end of speech to transcript, p50 / p95", "stt"),
            ("Latency, parse, p50 / p95", "parse"),
            ("Latency, total, p50 / p95", "total")]
    for label, k in rows:
        cells = []
        for s in systems:
            a = sp["systems"][s]["all"]
            if k is None:
                cells.append(f"{a['clips']} ({a['no_transcript']} / {a['errors']})")
            elif k in ("stt", "parse", "total"):
                cells.append(f"{_ms(a[f'{k}_latency_ms_p50'])} / {_ms(a[f'{k}_latency_ms_p95'])}")
            else:
                v = a.get(k)
                cells.append(f"{_n(v)} / {n}" if k.startswith(("saved", "wrong", "flagged")) else _n(v))
        out.append(f"| {label} | " + " | ".join(cells) + " |")
    out += ["", "Quiet vs noisy, end-to-end F1 and silently wrong bills:", ""]
    for s in systems:
        parts = [f"{c} F1 {_n(a['item_f1'])}, wrong {a['saved_silently_wrong_with_checksum']}/{a['clips']}"
                 for c, a in sp["systems"][s]["by_condition"].items()]
        out.append(f"- `{s}`: " + "; ".join(parts))
    if sp.get("errors"):
        out += ["", f"Errors this run: {len(sp['errors'])} (details in `speech_results.json`)."]
    return out


def backtest_section(bt: dict) -> list[str]:
    s = bt["summary"]
    b, a, c = s["baseline"], s["stockbridge"], s["change"]
    rng = lambda p, k: f"{s[p]['range'][k][0]:,} to {s[p]['range'][k][1]:,}"  # noqa: E731
    return [
        f"### Agent backtest: {bt['shops']}-shop route, {bt['days']} days, {bt['seeds']} seeds ({SYN})", "",
        "Simulated shops, demand (with a demand shift on day 30), restocks in whole cases and owner answers. The agent "
        "runs one cycle per weekly route day with the same CP-SAT planner. It is the in-memory agent with the "
        "database agent's memory and expiry rules re-implemented in the backtest (14-day memory of a no or an "
        "\"only some\", at most 4 rounds, unanswered requests expire as a no); the database service itself is not "
        "called (`tests/test_agent_cycle.py` checks it on Postgres). Baseline and agent see the same demand and "
        "restock draws.", "",
        "| Mean over seeds (range) | No agent | Stockbridge |", "|---|---|---|",
        f"| Stock expired on shelves (₹ at cost) | {b['expired_value']:,} ({rng('baseline', 'expired_value')}) | "
        f"**{a['expired_value']:,}** ({rng('stockbridge', 'expired_value')}), {c['expired_value_pct']:+.1f}% |",
        f"| Stock-outs (shop-item-days with unmet demand) | {b['stockout_days']:,} | {a['stockout_days']:,} "
        f"({c['stockout_days_pct']:+.1f}%) |",
        f"| Sales lost to stock-outs (₹ at retail) | {b['lost_value']:,} ({rng('baseline', 'lost_value')}) | "
        f"{a['lost_value']:,} ({rng('stockbridge', 'lost_value')}), {c['lost_sales_value_pct']:+.1f}% |",
        f"| Moves committed (units) | 0 | {a['moves']:,} ({a['moved_units']:,}) |",
        f"| Owner requests | 0 | {a['owner_requests']:,} ({a['owner_requests_per_shop_per_week']} per shop per calendar week) |",
        f"| Requests that expired unanswered | 0 | {a['unanswered']:,} |",
        f"| Memory rows written (a no or \"only some\") | 0 | {a['memory_rows']:,} |",
        f"| Brand claims drafted (too late to move) | 0 | {a['claims']:,} |",
        "", "Expired-stock change per seed: " + ", ".join(f"{x:+.1f}%" for x in c["expired_value_pct_per_seed"]) + ".",
    ]


def _lakh(v: float) -> str:
    if abs(v) >= 1e7:
        return f"₹{v / 1e7:,.2f} Cr"
    return f"₹{v / 1e5:,.1f} lakh" if abs(v) >= 1e5 else f"₹{v:,.0f}"


def calibrated_section(bt: dict) -> list[str]:
    """The calibrated distributor backtest (evals/backtest.py, world `calibrated`): per distributor per year."""
    s, y, w = bt["summary"], bt["summary"]["distributor_year"], bt["params"]
    b, a = s["baseline"], s["stockbridge"]
    pr = lambda lo_hi: f"{_lakh(lo_hi[0])} to {_lakh(lo_hi[1])}"  # noqa: E731
    per_seed = y["expired_pct_of_sales_baseline_per_seed"]
    dsales = y["sales_value"] - y["sales_value_agent"]
    runtime = bt.get("runtime_note") or f"{bt['runtime_s'] / 60:.1f} min"
    lines = [
        f"### Calibrated distributor backtest: {bt['shops']} shops on {len(bt['routes'])} routes, {bt['days']} days, "
        f"{bt['seeds']} seeds ({SYN})", "",
        "The same agent, planner and rules as the backtest above, in a bigger world whose inputs were changed so that, "
        "**without the agent**, expired stock is about 1.5-3% of the distributor's sales. That target is an industry "
        "estimate, not a measurement (ShelfLifePro, a vendor, in `docs/research/MARKET.md` section 2: ₹22-45 lakh a "
        "year for a ₹15 Cr distributor). Only the world's inputs were changed, never the result; the parameters were "
        "chosen on the no-agent run alone, then the agent was run with them and nothing was tuned after. Each route "
        f"is its own twin and agent, as in the product (routes of {', '.join(map(str, sorted(set(bt['routes']))))} shops). Sales = units delivered to "
        "shops on restocks, at the distributor's unit cost; expired stock is valued the same way.", "",
        f"| Per distributor per year, mean of {bt['seeds']} seeds (range) | No agent | Stockbridge |", "|---|---|---|",
        f"| Sales to shops (₹ at distributor cost) | {_lakh(y['sales_value'])} ({_lakh(y['sales_per_shop'])} per shop; "
        f"benchmark {_lakh(y['benchmark_sales_per_shop'])}) | {_lakh(y['sales_value_agent'])} |",
        f"| Stock expired on shelves (₹ at cost) | {_lakh(y['expired_value_baseline'])} "
        f"({pr(s['baseline']['range']['expired_value'])}) | **{_lakh(y['expired_value_agent'])}** "
        f"({pr(s['stockbridge']['range']['expired_value'])}), {y['expired_cut_pct']:+.1f}% |",
        f"| Expired as % of sales (both on the no-agent sales) | {y['expired_pct_of_sales_baseline']}% "
        f"(seeds {min(per_seed)}% to {max(per_seed)}%) "
        f"| {y['expired_pct_of_sales_agent']}% |",
        f"| Clearance markdown (moved on clearance x (cost - clearance price)) | 0 | {_lakh(y['markdown_value'])} |",
        f"| **Net saved** (expiry avoided - markdown; shops and distributor together) | | **{_lakh(y['net_saved'])}** "
        f"({_lakh(y['net_saved_range'][0])} to {_lakh(y['net_saved_range'][1])}) |",
        f"| Fee ({bt['shops']} shops x ₹150 x 12) | | {_lakh(y['fee'])}: net saved is {y['net_saved_per_fee']}x the fee |",
        f"| **Without the opening stock** (made up for day 0; the every-year figure): expired, % of sales | "
        f"{_lakh(y['expired_value_baseline_ex_opening'])}, {y['expired_pct_of_sales_baseline_ex_opening']}% | "
        f"{_lakh(y['expired_value_agent_ex_opening'])}, {y['expired_cut_pct_ex_opening']:+.1f}%; net saved "
        f"{_lakh(y['net_saved_ex_opening'])}, {y['net_saved_per_fee_ex_opening']}x the fee |",
        f"| Moves committed; net saved per move (break-even handling cost) | 0 | {y['moves_per_shop_per_week']} per "
        f"shop per week; ₹{y['net_saved_per_move']:,.0f} a move |",
        f"| Stock-outs (shop-item-days with unmet demand) | {y['stockout_days_baseline']:,} | "
        f"{y['stockout_days_agent']:,} ({s['change']['stockout_days_pct']:+.1f}%) |",
        f"| Sales lost to stock-outs (₹ at retail) | {_lakh(y['lost_sales_baseline'])} | "
        f"{_lakh(y['lost_sales_agent'])} ({s['change']['lost_sales_value_pct']:+.1f}%) |",
        f"| Units moved between shops (take-back / clearance) | 0 | {a['moved_units']:,} "
        f"({a['takeback_units']:,} / {a['clearance_units']:,}) |",
        f"| Owner requests answered or timed out (asks cancelled after a holder's no are not counted) | 0 | "
        f"{a['owner_requests']:,} ({y['owner_requests_per_shop_per_week']} per shop per week; "
        f"{a['unanswered']:,} unanswered) |",
        f"| Stock left at the end that the twin expects to expire later (₹ at cost) | "
        f"{_lakh(b['year_end_at_risk_value'])} | {_lakh(a['year_end_at_risk_value'])} |",
        f"| Expired stock that came from the opening stock (share) | "
        f"{100 * b['expired_opening_value'] / max(1, b['expired_value']):.0f}% | "
        f"{100 * a['expired_opening_value'] / max(1, a['expired_value']):.0f}% |",
        "", "Expired-stock change per seed: " + ", ".join(f"{x:+.1f}%" for x in s["change"]["expired_value_pct_per_seed"])
        + f". Runtime: {runtime} with {bt['jobs']} processes "
        f"({b['shop_items']:,} shop-items per distributor; per seed {a['solves']:,} planner solves, "
        f"{a['solves_stopped_early']:,} of them stopped on the solver budget with a feasible, not proven best, plan).",
        "",
        "**What changed from the backtest above, and why** (all synthetic inputs):", "",
        "| Input | Above | Here | Why |", "|---|---|---|---|",
        f"| Shops | 40, one route | {bt['shops']}, routes of at most {w['route_shops']} | a distributor with "
        "4-6 weekly beats of 25-40 shops (MARKET.md section 1, an estimate) |",
        f"| Days | 90 | {bt['days']}, after a {w['burn_in']}-day burn-in that is not counted | a year, from a settled "
        "state rather than made-up opening stock |",
        f"| SKUs | 17 real items | each real item plus {w['variants'] - 1} synthetic stand-ins of the same price, cost "
        f"and case size; shelf life x {w['shelf_spread'][0]}-{w['shelf_spread'][1]} | a distributor carries hundreds "
        "of SKUs and a kirana buys dozens of them |",
        f"| Share of SKUs a shop stocks | 55% | {round(100 * w['stock_p'])}% | |",
        f"| Selling rate at a median shop (units a day) | 1.2 fast lines, 0.12-0.5 slow categories | "
        f"{w['other_rate']} fast lines, {min(w['base_rate'].values())}-{max(w['base_rate'].values())} slow "
        "categories | demand split across more SKUs |",
        f"| Spread of selling rates (log-normal sigma) | 0.8 | {w['rate_sigma']} | the long tail of slow SKUs in every "
        "kirana |",
        f"| Restock | below 10 days of cover, order 21 days | below {w['reorder_days']:g} days, order "
        f"{w['cover_days']:g} days | always whole cases |",
        f"| Shelf life left on arrival | 50-80% | {round(100 * w['fresh'][0])}-{round(100 * w['fresh'][1])}% | stock "
        "passes a company depot and a distributor godown first |",
        f"| Demand shifts | day 30 only | days {', '.join(str(d) for d in w['shift_days'])} | demand keeps changing "
        "through a year |",
        "",
        "**Read with care.** This is a simulation. An approved move lands on the receiver's shelf the same day (the "
        "product delivers it on the next van day, about 2 days later) and no drop fails (ideal execution); owners "
        "answer as simulated above; handling cost of a move is not counted. Each owner "
        "request is one lot for one shop, so a busy shop gets many a week; grouping them into one list per van day "
        f"is not modelled. Moved stock replaces some restocks, so deliveries are {_lakh(dsales)} lower; at the "
        f"distributor's 3.5-5% margin (MARKET.md) that is {_lakh(dsales * 0.035)} to {_lakh(dsales * 0.05)} of margin "
        "a year, not netted above. CP-SAT runs here with one worker and a fixed deterministic budget per solve (the product "
        "uses 8 workers and 1.2 s), so a re-run gives the same numbers. Expiry is "
        "on kirana shelves only (not in the distributor's godown or van). Who bears the loss varies: in the "
        "industry reports, distributors take expired stock back from shops and often cannot claim it from the "
        "brand (MARKET.md section 2). The 1.5-3% target is a vendor claim, so read the result as \"if expiry "
        "is about this share of sales, the agent cuts it by this much in our simulation\".",
    ]
    sens = bt.get("sensitivity")
    if sens:
        z = sens["summary"]["distributor_year"]
        lines += ["", f"**Sensitivity: a low-expiry world** (`--world conservative`, {sens['seeds']} seeds, same "
                  "shops, days and rules; the first guess in the log below, with the real items' selling rates). "
                  f"Without the agent {z['expired_pct_of_sales_baseline']}% of sales expires "
                  f"({_lakh(z['expired_value_baseline'])} a year on {_lakh(z['sales_value'])} of sales); with it "
                  f"{_lakh(z['expired_value_agent'])} ({z['expired_cut_pct']:+.1f}%). Net saved "
                  f"{_lakh(z['net_saved'])}, {z['net_saved_per_fee']}x the {_lakh(z['fee'])} fee."]
    log = bt.get("calibration_log") or []
    if log:
        lines += ["", "**Calibration log** (no-agent runs only, one 34-shop route, 365 days, seeds 1-4; re-run with "
                  "`python -m evals.backtest --calibration-log`; target 1.5-3% of sales and about ₹7.5 lakh per "
                  "shop-year):", "", "| Inputs tried | Expired, % of sales | Sales per "
                  "shop-year |", "|---|---|---|"]
        lines += [f"| {r['change']} | {r['expired_pct']}% | {_lakh(r['sales_per_shop'])} |" for r in log]
    return lines


def compare_section(cmp: dict) -> list[str]:
    """Same world, different rules: every policy sees the same demand, restocks and owner answer odds."""
    pol = cmp["policies"]
    lines = [f"### Same shops, different rules: {cmp['shops']}-shop route, {cmp['days']} days, {cmp['seeds']} seeds, "
             f"{cmp['world']} world ({SYN})", "",
             "Each row replays the same simulated route with a different rule for expiring stock. The simple rule "
             "sends each expiring lot to the route's fastest seller of that item, asking both owners like the agent "
             "does. \"Without memory\" is Stockbridge that forgets every earlier no. The ideal case has every owner "
             "answer yes, which no real route will do; it shows the ceiling.", "",
             "| Rule (mean over seeds) | Expired on shelves (₹ at cost) | Change | Net saved (₹) | Stock-outs | "
             "Owner asks | Moves |", "|---|---|---|---|---|---|---|"]
    for p in ("baseline", "simple", "no_memory", "stockbridge", "always_yes"):
        r = pol[p]
        name = f"**{r['label']}**" if p == "stockbridge" else r["label"]
        ch = "" if p == "baseline" else f"{r['expired_change_pct']:+.1f}%"
        lines.append(f"| {name} | {r['expired_value']:,.0f} | {ch} | {r['net_saved']:,.0f} | "
                     f"{r['stockout_days']:,.0f} | {r['owner_requests']:,.0f} | {r['moves']:,.0f} |")
    sb, simple, nm = pol["stockbridge"], pol["simple"], pol["no_memory"]
    cut = 100 * (simple["expired_value"] - sb["expired_value"]) / simple["expired_value"]
    lines += ["", f"Against the simple rule, Stockbridge leaves {cut:.0f}% less stock to expire and saves "
              f"₹{sb['net_saved'] - simple['net_saved']:,.0f} more. Simulated owners answer each ask afresh and never "
              "mind being asked again, so this simulation gives memory of a no no credit for sparing them"
              + (f"; here it even costs stock (without it, ₹{sb['expired_value'] - nm['expired_value']:,.0f} less expires)"
                 if nm["expired_value"] < sb["expired_value"] else "")
              + "; it is kept because real owners do mind."]
    if cmp["world"] == "legacy":
        lines += ["", "This world uses the product's planner with its 1.2 s wall-clock limit, so on a busy machine "
                  "a row can move by a few rupees; the calibrated world uses a fixed solver budget and repeats exactly."]
    return lines


def write_report(out: Path, res: dict) -> str:
    meta = {"generated_at": dt.datetime.now(dt.UTC).replace(microsecond=0).isoformat(), "git_sha": _git_sha()}
    lines = ["# Stockbridge evals", "",
             f"Generated by `uv run python -m evals.report` (from `backend/`) at {meta['generated_at']}, "
             f"commit `{meta['git_sha']}`. Every number says where it came from: **{SYN}**, **team-written script "
             "text**, or **measured on N team-recorded clips (not real shop counters)**. None of it is from real shops.",
             ""]
    lines += speech_section(res["speech"]) + [""]
    lines += script_section(res["script_text"]) + [""]
    lines += capture_section(res["capture_rules"], res.get("capture_combined"), res.get("capture_llm_first"),
                             res.get("capture_before")) + [""]
    lines += english_section(_load(out / "capture_rules_en.json") or _load(RESULTS / "capture_rules_en.json"),
                             _load(out / "capture_combined_en.json") or _load(RESULTS / "capture_combined_en.json"))
    lines += backtest_section(res["backtest"]) + [""]
    if res.get("backtest_calibrated"):
        lines += calibrated_section(res["backtest_calibrated"]) + [""]
    for name in ("backtest_compare.json", "backtest_compare_calibrated.json"):
        cmp = _load(out / name) or _load(RESULTS / name)
        if cmp:
            lines += compare_section(cmp) + [""]
    lines += ["## How to reproduce", "", "See `backend/evals/README.md`. Seeds are fixed; model answers are cached "
              "locally, so a re-run with the same cache gives the same numbers."]
    text = "\n".join(lines) + "\n"
    (out / "REPORT.md").write_text(text, encoding="utf-8")
    _save(out, "evals.json", dashboard_json(res, meta))
    return text


# ---------- evals.json ----------
def _m(key: str, label: str, value: object, unit: str, source: str, n: int | None = None, **extra: object) -> dict:
    return {"key": key, "label": label, "value": value, "unit": unit, "source": source, "n": n, **extra}


def dashboard_json(res: dict, meta: dict) -> dict:
    """Flat, labelled metrics for the dashboard's Impact and Evals page. `source` is one of
    measured_team_clips | team_script_text | synthetic; `status` pending means no number to show."""
    sections = []
    sp = res["speech"]
    if sp["status"] == "measured":
        src, n = "measured_team_clips", sp["clips"]
        metrics = []
        for name, sysres in sp["systems"].items():  # every system and parser that was measured
            a = sysres["all"]
            slug = name.replace("+", "_")
            metrics += [
                _m(f"{slug}_item_f1", f"Item F1, {name}", a.get("item_f1"), "ratio", src, n, system=name),
                _m(f"{slug}_item_word_error", f"Item-word error rate, {name}", a.get("item_word_error_rate"), "ratio",
                   src, n, system=name),
                _m(f"{slug}_silent_wrong", f"Bills saved wrong without warning, {name}",
                   a.get("saved_silently_wrong_with_checksum"), "bills", src, n, system=name),
                _m(f"{slug}_wrong_without_checksum", f"Bills wrong without the checksum, {name}",
                   a.get("wrong_without_checksum"), "bills", src, n, system=name),
                _m(f"{slug}_taps_per_saved_sale", f"Taps per saved sale, {name}", a.get("taps_per_saved_sale"), "taps",
                   src, n, system=name),
                _m(f"{slug}_latency_p50", f"End of speech to bill p50, {name}", a.get("total_latency_ms_p50"), "ms",
                   src, a.get("stt_completed"), system=name),
                _m(f"{slug}_latency_p95", f"End of speech to bill p95, {name}", a.get("total_latency_ms_p95"), "ms",
                   src, a.get("stt_completed"), system=name),
            ]
            for cond, c in sysres["by_condition"].items():
                metrics.append(_m(f"{slug}_item_f1_{cond}", f"Item F1, {name}, {cond}", c.get("item_f1"), "ratio",
                                  src, c.get("clips"), system=name, condition=cond))
        sections.append({"id": "speech", "status": "measured", "label": sp["label"], "metrics": metrics})
    else:
        sections.append({"id": "speech", "status": "pending", "label": sp["note"], "metrics": []})
    st = res["script_text"]
    r = st["parsers"]["rules"]
    sections.append({"id": "script_text", "status": "measured", "label": st["label"], "metrics": [
        _m("script_saved_correct", "Script lines saved correct (rule parser)",
           r["saved_auto_correct"] + r["saved_after_taps_correct"], "bills", "team_script_text", st["lines"]),
        _m("script_silent_wrong", "Script lines saved wrong without warning (rule parser)",
           r["saved_silently_wrong_with_checksum"], "bills", "team_script_text", st["lines"]),
    ] + ([_m("script_saved_correct_combined", "Script lines saved correct (rules + LLM parser)",
             st["parsers"]["combined"]["saved_auto_correct"] + st["parsers"]["combined"]["saved_after_taps_correct"],
             "bills", "team_script_text", st["lines"])] if "combined" in st["parsers"] else [])})
    cr, cl = res["capture_rules"], res.get("capture_combined")
    # The rules + LLM parser (what the app runs, and what the deck quotes) comes first, then the rule parser alone.
    cap = []
    if cl:
        cap += [
            _m("capture_saved_no_tap_combined", "UPI bills saved correct with no tap, rules + LLM parser + checksum",
               cl["auto_saved_correct"], "bills", "synthetic", cl["upi_sales"]),
            _m("capture_silent_wrong_combined", "UPI bills saved wrong without warning, rules + LLM parser + checksum",
               cl["saved_silently_wrong"], "bills", "synthetic", cl["upi_sales"]),
            _m("capture_wrong_no_checksum_combined", "UPI bills wrong without the checksum, rules + LLM parser",
               cl["baseline_no_checksum_wrong_bills_upi"], "bills", "synthetic", cl["upi_sales"]),
            _m("capture_item_f1_combined", "Item F1, rules + LLM parser", cl["item_f1"], "ratio", "synthetic", cl["n"]),
            _m("capture_llm_latency_p50", "LLM parse latency, p50", cl.get("llm_latency_ms_p50"), "ms", "synthetic",
               cl.get("llm_answers")),
            _m("capture_llm_latency_p95", "LLM parse latency, p95", cl.get("llm_latency_ms_p95"), "ms", "synthetic",
               cl.get("llm_answers")),
        ]
    cap += [
        _m("capture_saved_no_tap_rules", "UPI bills saved correct with no tap, rule parser + checksum",
           cr["auto_saved_correct"], "bills", "synthetic", cr["upi_sales"]),
        _m("capture_silent_wrong_rules", "UPI bills saved wrong without warning, rule parser + checksum",
           cr["saved_silently_wrong"], "bills", "synthetic", cr["upi_sales"]),
        _m("capture_wrong_no_checksum_rules", "UPI bills wrong without the checksum, rule parser",
           cr["baseline_no_checksum_wrong_bills_upi"], "bills", "synthetic", cr["upi_sales"]),
        _m("capture_item_f1_rules", "Item F1, rule parser", cr["item_f1"], "ratio", "synthetic", cr["n"]),
    ]
    sections.append({"id": "capture", "status": "measured", "label": f"{cr['n']} synthetic counter conversations",
                     "llm_kept_from_last_run": bool(cl and cl.get("kept_from_last_run")),
                     "llm_measured_at": cl.get("measured_at") if cl else None, "metrics": cap})
    cal = res.get("backtest_calibrated")
    if cal:
        sections.append(distributor_section(cal))
    else:  # no calibrated run saved: the 40-shop route
        bt = res["backtest"]["summary"]
        sb, ag = bt["baseline"], bt["stockbridge"]
        lab = "synthetic 40-shop route, 90 days, 5 seeds"
        sections.append({"id": "backtest", "status": "measured", "label": lab, "metrics": [
            _m("expired_value_baseline", "Expired stock, no agent", sb["expired_value"], "INR", "synthetic", 5),
            _m("expired_value_agent", "Expired stock, Stockbridge", ag["expired_value"], "INR", "synthetic", 5),
            _m("expired_value_change", "Change in expired stock", bt["change"]["expired_value_pct"], "percent",
               "synthetic", 5),
            _m("stockout_days_change", "Change in stock-out days", bt["change"]["stockout_days_pct"], "percent",
               "synthetic", 5),
            _m("lost_sales_change", "Change in sales lost to stock-outs", bt["change"]["lost_sales_value_pct"],
               "percent", "synthetic", 5),
            _m("units_moved", "Units moved between shops", ag["moved_units"], "units", "synthetic", 5),
            _m("owner_requests_per_shop_week", "Owner requests per shop per calendar week",
               ag["owner_requests_per_shop_per_week"], "requests", "synthetic", 5),
        ]})
    return {**meta, "sources": {"synthetic": SYN, "team_script_text": "team-written script text, no speech",
                                "measured_team_clips": "measured on N team-recorded clips (not real shop counters)"},
            "sections": sections}


def distributor_section(cal: dict) -> dict:
    """The calibrated distributor year (200 shops, a year) for the dashboard. The headline keys carry the figure
    without the made-up opening stock (what a distributor would see every year), as the deck quotes it."""
    y, ch, n = cal["summary"]["distributor_year"], cal["summary"]["change"], cal["seeds"]
    routes = len(cal["routes"])
    lab = (f"synthetic distributor: {cal['shops']} shops on {routes} routes, {cal['days']} days, {n} seeds; "
           "per year, at cost; expiry leaves out the made-up opening stock unless it says so")
    return {"id": "backtest", "status": "measured", "label": lab, "metrics": [
        _m("expired_value_baseline", "Expired stock a year, no agent", y["expired_value_baseline_ex_opening"], "INR",
           "synthetic", n),
        _m("expired_value_agent", "Expired stock a year, with Stockbridge", y["expired_value_agent_ex_opening"], "INR",
           "synthetic", n),
        _m("expired_value_change", "Change in expired stock", y["expired_cut_pct_ex_opening"], "percent",
           "synthetic", n),
        _m("expired_value_change_with_opening", "Change in expired stock, counting the made-up opening stock",
           y["expired_cut_pct"], "percent", "synthetic", n),
        _m("net_saved", "Saved a year by shops and distributor, after clearance discounts",
           y["net_saved_ex_opening"], "INR", "synthetic", n),
        _m("fee", f"Stockbridge fee a year ({cal['shops']} shops at ₹150 a month)", y["fee"], "INR", "synthetic", n),
        _m("stockout_days_change", "Change in stock-out days", ch["stockout_days_pct"], "percent", "synthetic", n),
        _m("owner_requests_per_shop_week", "Owner requests per shop per week", y["owner_requests_per_shop_per_week"],
           "requests", "synthetic", n),
    ]}


def rebuild_json(out: Path) -> None:
    """Re-write evals.json from the results already saved in `out`, keeping its date and commit. Runs nothing: for a
    change in what the dashboard reads, not in what was measured."""
    res = {k: _load(out / f) for k, f in (("capture_rules", "capture_rules.json"),
                                          ("capture_combined", "capture_combined.json"),
                                          ("script_text", "script_text.json"), ("speech", "speech_results.json"),
                                          ("backtest", "backtest.json"),
                                          ("backtest_calibrated", "backtest_calibrated.json"))}
    old = _load(out / "evals.json") or {}
    meta = {"generated_at": old.get("generated_at", "unknown"), "git_sha": old.get("git_sha", "unknown")}
    _save(out, "evals.json", dashboard_json(res, meta))


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--json-only", action="store_true", help="rebuild evals.json from the saved results; run nothing")
    ap.add_argument("--only", choices=["speech", "backtest"], default=None)
    ap.add_argument("--no-llm", action="store_true")
    ap.add_argument("--offline", action="store_true")
    ap.add_argument("--out", type=Path, default=RESULTS)
    a = ap.parse_args()
    if a.json_only:
        rebuild_json(a.out)
        print(f"Rebuilt {a.out / 'evals.json'} from the saved results")
        return
    if a.only == "backtest":  # report only: every part from its saved JSON
        res = {k: _load(a.out / f) or _load(RESULTS / f) for k, f in (
            ("capture_rules", "capture_rules.json"), ("script_text", "script_text.json"),
            ("speech", "speech_results.json"), ("backtest", "backtest.json"), ("capture_before", BEFORE),
            *((k, f"{k}.json") for k, _ in MODEL_PARTS))}
    else:
        res = collect(a.out, a.only == "speech", not a.no_llm, a.offline)
    res["backtest_calibrated"] = _load(a.out / "backtest_calibrated.json") or _load(RESULTS / "backtest_calibrated.json")
    if res["backtest_calibrated"]:
        res["backtest_calibrated"]["calibration_log"] = (_load(a.out / "backtest_calibration_log.json")
                                                         or _load(RESULTS / "backtest_calibration_log.json"))
        res["backtest_calibrated"]["sensitivity"] = (_load(a.out / "backtest_conservative.json")
                                                     or _load(RESULTS / "backtest_conservative.json"))
    write_report(a.out, res)
    print(f"Wrote {a.out / 'REPORT.md'} and {a.out / 'evals.json'}")


if __name__ == "__main__":
    main()
