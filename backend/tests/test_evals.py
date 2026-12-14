"""The evals' own logic: clip discovery, scoring, the pending note, the report and the backtest memory.

No network: Sarvam is a fake transcriber and audio is a generated tone. Nothing here needs Postgres.
"""
from __future__ import annotations

import array
import json
import math
import wave
from collections import Counter
from pathlib import Path
from types import SimpleNamespace

from evals import eval_capture, eval_speech, report
from evals.backtest import Memory
from evals.cache import Store, percentile

RESULTS = Path(__file__).resolve().parents[1] / "evals" / "results"


def tone_pcm(speech_s: float = 1.0, silence_s: float = 1.0) -> bytes:
    rate = eval_speech.RATE
    a = array.array("h", [int(8000 * math.sin(2 * math.pi * 220 * i / rate)) for i in range(int(rate * speech_s))])
    a.extend([0] * int(rate * silence_s))
    return a.tobytes()


def write_wav(path: Path, pcm: bytes) -> None:
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(eval_speech.RATE)
        w.writeframes(pcm)


def test_clip_names_follow_the_protocol(tmp_path):
    for name in ("c01_P_noisy.m4a", "c12_D_quiet.wav", "c12_D_quiet.m4a", "c99_X_loud.m4a", "notes.txt",
                 "device_text.csv"):
        (tmp_path / name).write_bytes(b"x")
    clips, skipped = eval_speech.find_clips(tmp_path)
    assert [(c.clip_id, c.speaker, c.condition) for c in clips] == [("c01", "P", "noisy"), ("c12", "D", "quiet")]
    assert "c99_X_loud.m4a" in skipped and "notes.txt" in skipped
    assert any("second file for c12" in s for s in skipped)
    assert "device_text.csv" not in skipped


def test_truth_and_script_agree_with_the_catalogue():
    truth, script = eval_speech.load_truth(), eval_speech.load_script()
    cat, terms = eval_speech.production_catalogue()
    assert set(truth) == set(script) and len(truth) == 30
    assert all(i in cat.by_id for items, _ in truth.values() for i in items)
    for items, total in truth.values():  # the truth totals are the catalogue prices
        assert sum(cat.by_id[i].price * q for i, q in items.items()) == total * 100
    assert len(terms) == 50 and len({t.casefold() for t in terms}) == 50
    assert {ln.condition for ln in script.values()} == {"quiet", "noisy"}


def test_keyterms_never_come_from_the_clips():
    _, terms = eval_speech.production_catalogue()
    _, again = eval_speech.production_catalogue()
    assert terms == again  # a fixed function of the catalogue alone
    import inspect
    src = inspect.getsource(eval_speech.production_catalogue)
    assert "truth" not in src and "script" not in src


def test_skeleton_matches_across_scripts():
    sk = eval_speech.skeleton
    assert sk("maggi") == sk("मैगी")
    assert sk("colgate") == sk("कोलगेट")
    assert sk("paanch") == sk("पांच")
    assert sk("surf") == sk("सर्फ़")
    assert sk("bada") != sk("chhota")


def test_item_word_errors_count_only_item_words():
    cat, _ = eval_speech.production_catalogue()
    keys = eval_speech.item_word_keys(cat)
    ref = "Bhaiya, do maggi de do... aur ek double roti."
    assert eval_speech.item_word_errors(ref, ref, keys) == (0, 3)
    assert eval_speech.item_word_errors(ref, "भैया दो मैगी दे दो और एक डबल रोटी", keys) == (0, 3)
    assert eval_speech.item_word_errors(ref, "bhaiya do maggi de do aur ek", keys) == (2, 3)
    assert eval_speech.item_word_errors(ref, "bhaiya do maggi de do aur ek double roti haan ji", keys)[0] == 0


def test_speech_end_from_energy():
    assert abs(eval_speech.speech_end_s(tone_pcm(1.0, 1.0)) - 1.0) < 0.05


def test_pending_when_no_clips(tmp_path):
    for folder in (None, tmp_path / "missing", tmp_path):
        res = eval_speech.run(folder, None)
        assert res["status"] == "pending"
        assert res["note"] == "real-clip results pending: no team clips recorded yet"
        assert "systems" not in res


def test_speech_eval_on_a_tiny_fixture(tmp_path):
    """One clip (c02: surf bada + two parle chhota, ₹40). With keyterms the fake hears it; without, nothing."""
    clips = tmp_path / "clips"
    clips.mkdir()
    write_wav(clips / "c02_P_quiet.wav", tone_pcm())
    (clips / "device_text.csv").write_text("clip_id,text\nc02,ek surf aur do parle\n", encoding="utf-8")
    calls = []

    def fake(pcm: bytes, terms, lang):
        calls.append((len(pcm), bool(terms), lang))
        return ("Ek surf bada dena, aur do parle chhota." if terms else "", 640.0)

    def raw(path: Path) -> bytes:
        with wave.open(str(path)) as w:
            return w.readframes(w.getnframes())

    store = Store("t", directory=tmp_path / "cache")
    res = eval_speech.run(clips, fake, store=store, decoder=raw)
    assert res["status"] == "measured" and res["clips"] == 1
    assert res["sarvam_live_calls_this_run"] == 2 and len(calls) == 2 and calls[0][2] == "hi"
    assert res["label"] == "measured on 1 team-recorded clips (not real shop counters)"
    kt = res["systems"]["sarvam_keyterms+rules"]["all"]
    assert kt["saved_auto_correct"] == 1 and kt["saved_silently_wrong_with_checksum"] == 0
    assert kt["item_f1"] == 1.0 and kt["item_word_error_rate"] == 0.0
    assert kt["stt_latency_ms_p50"] == 640.0
    none = res["systems"]["sarvam_no_keyterms+rules"]["all"]
    assert none["no_transcript"] == 1 and none["flagged_for_owner"] == 1 and none["item_recall"] == 0.0
    dev = res["systems"]["on_device+rules"]["all"]  # "surf" alone: the amount picks the pack; "parle" too
    assert dev["clips"] == 1 and dev["stt_latency_ms_p50"] is None
    assert "text" not in json.dumps(res["per_clip"])  # no transcripts in the results
    # A second run is free: everything comes from the cache.
    again = eval_speech.run(clips, None, store=Store("t", directory=tmp_path / "cache"), decoder=raw)
    assert again["sarvam_live_calls_this_run"] == 0
    # The same results from the cache. The parse time is measured again on this machine, so it may differ by 0.1 ms.
    timed = {"parse_latency_ms_p50", "parse_latency_ms_p95", "total_latency_ms_p50", "total_latency_ms_p95"}
    same = {k: v for k, v in again["systems"]["sarvam_keyterms+rules"]["all"].items() if k not in timed}
    assert same == {k: v for k, v in kt.items() if k not in timed}


def test_settle_never_saves_a_wrong_bill_silently():
    cat, _ = eval_speech.production_catalogue()
    from capture.capture import Line
    lines = [Line(1, ["surf_10", "surf_20"], "surf")]
    assert eval_speech.settle(lines, 2000, Counter({"surf_20": 1}), cat) == ("auto", Counter({"surf_20": 1}), 0)
    outcome, bill, _ = eval_speech.settle(lines, 3000, Counter({"surf_20": 1}), cat)
    assert outcome == "flagged" and not bill
    assert eval_speech.settle([], 2000, Counter({"surf_20": 1}), cat)[0] == "flagged"


def test_capture_eval_columns_are_comparable():
    res = eval_capture.run(40, 7, "rules")
    assert res["upi_sales"] + res["cash_sales"] == 40
    assert res["saved_silently_wrong"] <= res["baseline_no_checksum_wrong_bills_upi"]
    assert "saved_wrong_after_tap" in res


def test_combined_and_llm_first_read_the_same_answers(tmp_path, monkeypatch):
    """The model drops every count; the app's parser keeps the rules' counts, the old one doesn't."""
    from evals.cache import Store
    from speech import llm

    calls: list[str] = []

    def fake(system, user, **kw):  # noqa: ANN001, ANN202
        calls.append(user)
        return None if len(calls) % 5 == 0 else {"lines": []}  # every fifth call fails

    monkeypatch.setattr(llm, "chat_json", fake)
    monkeypatch.setattr(llm, "available", lambda: True)
    store = Store("t", tmp_path)
    combined = eval_capture.run(30, 7, "combined", store)
    first_calls = len(calls)
    old = eval_capture.run(30, 7, "llm_first", store)
    assert len(calls) == first_calls  # answers and failures replayed, never asked again
    assert combined["model_did_not_answer"] == old["model_did_not_answer"] > 0
    rules = eval_capture.run(30, 7, "rules")
    assert combined["auto_saved_correct"] == rules["auto_saved_correct"]  # "no items" from the model adds nothing


def test_older_column_is_left_out_without_a_measured_one():
    rules = eval_capture.run(20, 7, "rules")
    text = "\n".join(report.capture_section(rules, None, None, {**rules, "measured_at": "2026-12-05"}))
    assert "older prompt" not in text and "LLM parser: not run" in text


def test_report_says_pending_and_labels_every_metric(tmp_path):
    res = {"capture_rules": eval_capture.run(30, 7, "rules"), "capture_combined": None,
           "backtest": json.loads((RESULTS / "backtest.json").read_text()),
           "script_text": eval_speech.script_text_eval(), "speech": eval_speech.pending()}
    text = report.write_report(tmp_path, res)
    assert "Real-clip results pending: no team clips recorded yet" in text
    assert "LLM parser: not run" in text
    data = json.loads((tmp_path / "evals.json").read_text())
    speech = next(s for s in data["sections"] if s["id"] == "speech")
    assert speech["status"] == "pending" and speech["metrics"] == []
    for s in data["sections"]:
        for m in s["metrics"]:
            assert m["source"] in ("synthetic", "team_script_text", "measured_team_clips")


def test_backtest_memory_follows_the_service_rules():
    mem = Memory()
    reqs = {
        "R1": SimpleNamespace(id="R1", kind="take", shop_id="s1", item_id="maggi_14", status="declined", accepted_qty=0),
        "R2": SimpleNamespace(id="R2", kind="take", shop_id="s2", item_id="maggi_14", status="partial", accepted_qty=3),
        "R3": SimpleNamespace(id="R3", kind="take", shop_id="s3", item_id="maggi_14", status="declined", accepted_qty=0),
        "R4": SimpleNamespace(id="R4", kind="give", shop_id="s4", item_id="maggi_14", status="declined", accepted_qty=0),
    }
    mem.learn(SimpleNamespace(requests=reqs), unanswered={"R3"}, day=7)
    declined, caps = mem.active(8)
    assert declined == {("s1", "maggi_14")}  # R3 never answered: no long-term memory; R4 is the holder
    assert caps == {("s2", "maggi_14"): 3}
    assert mem.active(21) == (set(), {})  # 14 days later it is forgotten


def test_percentile_nearest_rank():
    assert percentile([], 50) is None
    assert percentile([1, 2, 3, 4], 50) == 2
    assert percentile([1, 2, 3, 4], 95) == 4


def test_dashboard_shows_the_calibrated_distributor_year():
    cal = json.loads((RESULTS / "backtest_calibrated.json").read_text())
    res = {"capture_rules": eval_capture.run(30, 7, "rules"), "capture_combined": None,
           "backtest": json.loads((RESULTS / "backtest.json").read_text()), "backtest_calibrated": cal,
           "script_text": eval_speech.script_text_eval(), "speech": eval_speech.pending()}
    data = report.dashboard_json(res, {"generated_at": "x", "git_sha": "x"})
    bt = [s for s in data["sections"] if s["id"] == "backtest"]
    assert len(bt) == 1 and "200 shops" in bt[0]["label"]  # the 40-shop route is no longer on the page
    m = {x["key"]: x for x in bt[0]["metrics"]}
    y = cal["summary"]["distributor_year"]
    assert m["expired_value_baseline"]["value"] == y["expired_value_baseline_ex_opening"]
    assert m["expired_value_change"]["value"] == y["expired_cut_pct_ex_opening"]
    assert all(x["source"] == "synthetic" and x["n"] == cal["seeds"] for x in bt[0]["metrics"])


def test_committed_evals_json_carries_the_decks_counter_numbers():
    """The Results page reads evals.json; its capture figures are the saved result file's, rules + LLM parser first
    (what the deck quotes: 216 of 224 with no tap, 0 wrong without warning, 46 wrong without the checksum)."""
    data = json.loads((RESULTS / "evals.json").read_text())
    cl = json.loads((RESULTS / "capture_combined.json").read_text())
    cap = next(s for s in data["sections"] if s["id"] == "capture")
    m = {x["key"]: x for x in cap["metrics"]}
    assert cap["metrics"][0]["key"] == "capture_saved_no_tap_combined"
    assert (m["capture_saved_no_tap_combined"]["value"], m["capture_saved_no_tap_combined"]["n"]) == (
        cl["auto_saved_correct"], cl["upi_sales"])
    assert m["capture_silent_wrong_combined"]["value"] == cl["saved_silently_wrong"]
    assert m["capture_wrong_no_checksum_combined"]["value"] == cl["baseline_no_checksum_wrong_bills_upi"]
    bt = next(s for s in data["sections"] if s["id"] == "backtest")
    assert "365 days" in bt["label"] and "200 shops" in bt["label"]
