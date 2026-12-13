"""Real-speech eval on the team-recorded counter clips (prompt 17, docs/field/).

Input
- `SPEECH_CLIPS_DIR` (backend/.env; never committed): clips named `<clip_id>_<P|D|A>_<quiet|noisy>.<ext>`
  (docs/field/recording_protocol.md). Optional `device_text.csv` (`clip_id,text`): what the phone's on-device
  SpeechRecognizer wrote for each clip, if someone noted it.
- `docs/field/clips_truth.csv` (items and the amount paid) and `docs/field/clip_script.md` (the words said).

Systems, per clip: (a) on-device text when given, (b) Sarvam saaras:v4 codemix WITH catalogue keyterms,
(c) Sarvam WITHOUT keyterms. Exactly two Sarvam calls per clip on the first run; transcripts are cached in
`backend/.cache/evals/` (git-ignored, keyed by the audio's sha256 and the settings), so re-runs make no calls.

No leakage: keyterms are what `speech.keyterms.for_shop` gives a shop with no sales history (the whole catalogue,
by item id), never the clip truth or the script. It is still a closed-catalogue, scripted test: every item said is
in the catalogue and the lines were written from its names. It is not open-vocabulary or natural counter speech. The parser gets the same full catalogue
(44 items, local names included), so it must find the right items among all of them.

Metrics, per system and parser, and split by quiet/noisy and by language:
- item-word error rate: the reference words that belong to item names (any token of a catalogue name), aligned
  to the transcript by edit distance; (substitutions + deletions) / item words. Recall-side: extra words the
  recogniser adds are not counted here (they show up in the parser's precision). Words are compared by a
  script-independent consonant skeleton, because codemix writes Hindi in Devanagari and English in Latin.
  Scored against the Say line, the words the speaker was asked to read (never the best of two references).
- item precision / recall / F1 (micro, item and quantity), twice: parser only (each line's first candidate pack,
  no amount, no owner) and end to end (the bill saved after the checksum and the simulated owner; a bill not saved
  counts all its items as missed);
- bills saved silently wrong, with the checksum (paid = the truth total; a simulated owner answers each question
  correctly) and without it (the parser's first candidate pack, no amount check);
- taps per saved sale (questions the owner answered, over the bills that were saved);
- latency p50/p95: end of speech (the last loud 20 ms frame of the audio, streamed at real-time pace) to the final
  transcript, the parse, and the sum. Measured on the networked run and stored with the cached transcript;
  a cached re-run reuses those first measurements, it never times the cache.

Audio is decoded to PCM in memory (ffmpeg via a pipe, or macOS afconvert via a temporary file deleted at once)
and streamed to Sarvam at real-time pace. Only aggregates and per-clip scores go to `evals/results/`; the
transcripts stay in the git-ignored cache.

Usage: python -m evals.eval_speech [--clips DIR] [--llm] [--offline]
  --offline: use cached transcripts only, never call Sarvam.
"""
from __future__ import annotations

import argparse
import array
import asyncio
import csv
import hashlib
import json
import math
import re
import shutil
import subprocess
import tempfile
import time
import unicodedata
import wave
from collections import Counter
from collections.abc import Callable
from dataclasses import dataclass, field
from pathlib import Path
from types import SimpleNamespace

from app.config import BACKEND, get_settings
from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import EXTRA_ITEMS, LOCAL_NAMES
from capture import capture, checksum
from capture.catalogue import Catalogue, from_rows, tokens
from evals.cache import Store, key, percentile
from evals.eval_capture import LAST, cached_llm
from speech import keyterms as kt
from speech.sarvam import SarvamError, SarvamStream

REPO = BACKEND.parent
TRUTH_CSV = REPO / "docs" / "field" / "clips_truth.csv"
SCRIPT_MD = REPO / "docs" / "field" / "clip_script.md"
RESULTS = BACKEND / "evals" / "results"
PENDING = "real-clip results pending: no team clips recorded yet"
LABEL = "measured on {n} team-recorded clips (not real shop counters)"
CLIP_RE = re.compile(r"^(c\d{2})_([PDA])_(quiet|noisy)\.([A-Za-z0-9]+)$")
AUDIO_EXT = {"m4a", "aac", "wav", "ogg", "mp3", "opus", "amr", "3gp", "caf", "flac", "webm"}
LANG_CODE = {"Hindi": "hi", "English": "en", "Hindi-English mix": "hi"}
RATE = 16000


# ---------- inputs ----------
@dataclass
class Clip:
    clip_id: str
    speaker: str
    condition: str
    path: Path


@dataclass
class ScriptLine:
    clip_id: str
    condition: str
    language: str
    say: str
    reading: str


def find_clips(folder: Path) -> tuple[list[Clip], list[str]]:
    """Clips that follow the naming rule, and the names that don't (reported, never guessed)."""
    clips: dict[str, Clip] = {}
    skipped: list[str] = []
    for p in sorted(folder.iterdir()):
        if p.is_dir() or p.name.startswith("."):
            continue
        m = CLIP_RE.match(p.name)
        if not m or m.group(4).lower() not in AUDIO_EXT:
            if p.name != "device_text.csv":
                skipped.append(p.name)
            continue
        if m.group(1) in clips:  # protocol: one file per clip id
            skipped.append(f"{p.name} (second file for {m.group(1)})")
            continue
        clips[m.group(1)] = Clip(m.group(1), m.group(2), m.group(3), p)
    return list(clips.values()), skipped


def load_truth(path: Path = TRUTH_CSV) -> dict[str, tuple[Counter, int]]:
    """clip_id -> (item counts, total paid in rupees)."""
    out = {}
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            items: Counter = Counter()
            for part in row["items"].split(";"):
                iid, q = part.split(":")
                items[iid.strip()] += int(q)
            out[row["clip_id"].strip()] = (items, int(row["total_amount"]))
    return out


def load_script(path: Path = SCRIPT_MD) -> dict[str, ScriptLine]:
    text = path.read_text(encoding="utf-8")
    out = {}
    for block in re.split(r"^### ", text, flags=re.M)[1:]:
        head = block.splitlines()[0]
        m = re.match(r"(c\d{2}) · .*· (quiet|noisy) · (.+)$", head.strip())
        say = re.search(r"\*\*Say:\*\*\s*(.+)", block)
        reading = re.search(r"\*\*Reading:\*\*\s*(.+)", block)
        if m and say:
            out[m.group(1)] = ScriptLine(m.group(1), m.group(2), m.group(3).strip(), say.group(1).strip(),
                                         reading.group(1).strip() if reading else "")
    return out


def load_device_text(folder: Path) -> dict[str, str]:
    p = folder / "device_text.csv"
    if not p.exists():
        return {}
    with p.open(encoding="utf-8") as f:
        return {r["clip_id"].strip(): r["text"] for r in csv.DictReader(f) if r.get("clip_id") and r.get("text")}


def production_catalogue() -> tuple[Catalogue, list[str]]:
    """The demo distributor's full catalogue as the API builds it (paise), and its keyterms in catalogue order."""
    rows = []
    for it in ITEMS:
        rows.append(SimpleNamespace(id=it.id, name=it.name, pack=it.pack, mrp_paise=it.price * 100,
                                    aliases=list(it.aliases), local_names={"en": [f"{it.name} {it.pack}"],
                                                                           **LOCAL_NAMES[it.id]}))
    for it in EXTRA_ITEMS:
        rows.append(SimpleNamespace(id=it.id, name=it.name, pack=it.pack, mrp_paise=it.mrp_paise,
                                    aliases=list(it.aliases), local_names={"en": [f"{it.name} {it.pack}"],
                                                                           **LOCAL_NAMES[it.id]}))
    # As speech.keyterms.for_shop ranks them for a shop with no sales yet: by item id.
    terms = kt.build([(r.id, [r.name, *r.aliases, *kt.local_name_list(r.local_names)])
                      for r in sorted(rows, key=lambda r: r.id)])
    return from_rows(rows), terms


# ---------- item-word error rate ----------
_DEVA = dict(zip("कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह",
                 ["k", "k", "g", "g", "n", "C", "C", "j", "j", "n", "t", "t", "d", "d", "n", "t", "t", "d", "d", "n",
                  "p", "f", "b", "b", "m", "", "r", "l", "v", "s", "s", "s", "h"], strict=True))
_NASAL = {"ं": "n", "ँ": "n"}  # anusvara, chandrabindu: "पांच" ~ "paanch"
_LATIN = [("chh", "C"), ("ch", "C"), ("sh", "s"), ("kh", "k"), ("gh", "g"), ("th", "t"), ("dh", "d"), ("bh", "b"),
          ("ph", "f"), ("jh", "j"), ("ck", "k"), ("ce", "se"), ("ci", "si"), ("c", "k"), ("q", "k"), ("w", "v"),
          ("z", "j"), ("x", "ks")]


def skeleton(token: str) -> str:
    """A rough consonant skeleton that is the same for 'maggi' and 'मैगी'. Digits are kept."""
    t = unicodedata.normalize("NFD", token.lower())
    if any("ऀ" <= ch <= "ॿ" for ch in t):
        out = "".join(ch if ch.isdigit() else _DEVA.get(ch) or _NASAL.get(ch, "") for ch in t)
    else:
        for a, b in _LATIN:
            t = t.replace(a, b)
        out = "".join(ch for ch in t if ch.isalnum() and ch not in "aeiouy")
    collapsed = ""
    for ch in out:
        if not collapsed or collapsed[-1] != ch:
            collapsed += ch
    return collapsed


def item_word_keys(cat: Catalogue) -> set[str]:
    """Skeletons of every word in every catalogue name (one-letter skeletons like 'ji' are dropped)."""
    keys = set()
    for it in cat.items:
        for name in (it.label, *it.aliases):
            for tok in tokens(name):
                k = skeleton(tok)
                if len(k) >= 2 and not k.isdigit():
                    keys.add(k)
    return keys


def item_word_errors(ref: str, hyp: str, keys: set[str]) -> tuple[int, int]:
    """(substitutions + deletions on reference item words, number of reference item words)."""
    r = [skeleton(t) for t in tokens(ref)]
    h = [skeleton(t) for t in tokens(hyp)]
    n, m = len(r), len(h)
    d = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1):
        d[i][0] = i
    for j in range(m + 1):
        d[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            d[i][j] = min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (r[i - 1] != h[j - 1]))
    errs, i, j = 0, n, m
    while i > 0 or j > 0:
        if i > 0 and j > 0 and d[i][j] == d[i - 1][j - 1] + (r[i - 1] != h[j - 1]):
            errs += r[i - 1] != h[j - 1] and r[i - 1] in keys
            i, j = i - 1, j - 1
        elif i > 0 and d[i][j] == d[i - 1][j] + 1:
            errs += r[i - 1] in keys
            i -= 1
        else:
            j -= 1
    return errs, sum(1 for x in r if x in keys)


# ---------- audio ----------
def decode(path: Path) -> bytes:
    """16 kHz mono 16-bit little-endian PCM, in memory."""
    if shutil.which("ffmpeg"):
        return subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "s16le", "-ac", "1", "-ar", str(RATE),
                               "-"], check=True, capture_output=True).stdout
    if shutil.which("afconvert"):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "clip.wav"
            subprocess.run(["afconvert", "-f", "WAVE", "-d", f"LEI16@{RATE}", "-c", "1", str(path), str(out)],
                           check=True, capture_output=True)
            with wave.open(str(out)) as w:
                return w.readframes(w.getnframes())
    raise RuntimeError("Need ffmpeg (brew install ffmpeg) or macOS afconvert to decode the clips.")


def speech_end_s(pcm: bytes, frame_ms: int = 20) -> float:
    """When speech ends: the last 20 ms frame louder than 25% of the loudest frame (RMS)."""
    samples = array.array("h", pcm[: len(pcm) // 2 * 2])
    step = RATE * frame_ms // 1000
    rms = [math.sqrt(sum(s * s for s in samples[i:i + step]) / step) for i in range(0, len(samples) - step + 1, step)]
    if not rms:
        return 0.0
    peak = max(rms)
    last = max((i for i, v in enumerate(rms) if v >= 0.25 * peak), default=len(rms) - 1)
    return (last + 1) * frame_ms / 1000


# A transcriber: (pcm, keyterms or None, language) -> (text, ms from end of speech to the final transcript, or None
# when no final transcript came back)
Transcriber = Callable[[bytes, list[str] | None, str], tuple[str, float | None]]


def sarvam_transcriber(api_key: str, url: str) -> Transcriber:
    def run(pcm: bytes, terms: list[str] | None, language: str) -> tuple[str, float | None]:
        return asyncio.run(_sarvam(api_key, url, pcm, terms, language))
    return run


async def _sarvam(api_key: str, url: str, pcm: bytes, terms: list[str] | None, language: str
                  ) -> tuple[str, float | None]:
    chunk = RATE * 2 // 10  # 100 ms
    finals: list[str] = []
    last_final = 0.0
    async with SarvamStream(api_key, url, language=language, keyterms=terms) as s:
        async def reader() -> None:
            nonlocal last_final
            async for t in s:
                if t.final and t.text.strip():
                    finals.append(t.text.strip())
                    last_final = time.perf_counter()

        task = asyncio.create_task(reader())
        start = time.perf_counter()
        for i in range(0, len(pcm), chunk):  # real-time pace, like the phone
            await s.send(pcm[i:i + chunk])
            await asyncio.sleep(max(0.0, start + (i + chunk) / (RATE * 2) - time.perf_counter()))
        sent = time.perf_counter()
        await s.flush()
        # Wait until finals stop: 1.5 s quiet after one arrived since the flush, 3 s if none, 10 s at most.
        while time.perf_counter() - sent < 10:
            idle = time.perf_counter() - max(sent, last_final)
            if task.done() or (last_final > sent and idle > 1.5) or idle > 3:
                break
            await asyncio.sleep(0.05)
        task.cancel()
        if task.done() and not task.cancelled() and task.exception():
            raise task.exception()  # type: ignore[misc]
    speech_end = start + speech_end_s(pcm)
    # A final before the energy-based end of speech (noise after the voice) is reported as 0 ms.
    return " ".join(finals), (max(0.0, (last_final - speech_end) * 1000) if finals else None)


# ---------- scoring ----------
def settle(lines: list, paid: int, truth: Counter, cat: Catalogue) -> tuple[str, Counter, int]:
    """Production checksum (the pool rule), with an owner who answers every question correctly.

    Returns (outcome, saved bill, taps). outcome: auto | after_taps | flagged.
    """
    if not lines:
        return "flagged", Counter(), 0
    res = checksum.reconcile_pool(lines, paid, catalogue=cat)
    taps = 0
    while res.status == "ask" and res.question and taps < 3:
        q = res.question
        taps += 1
        if q["kind"] == "confirm":
            bill = Counter({b["item_id"]: b["qty"] for b in q["bill"]})
            return ("after_taps", bill, taps) if bill == truth else ("flagged", Counter(), taps)
        opts = [o["item_id"] for o in q["options"]]
        if not opts:
            break
        pick = next((o for o in opts if o in truth), None)
        if pick is None:  # none of the options is right: the owner fixes the bill by hand
            return "flagged", Counter(), taps
        lines = checksum.apply_answer(lines, q["line"], pick)
        res = checksum.reconcile_pool(lines, paid, catalogue=cat)
    if res.status == "match":
        bill: Counter = Counter()
        for b in res.bill:  # two rows can carry the same item: add them up
            bill[b["item_id"]] += b["qty"]
        return ("auto" if taps == 0 else "after_taps"), bill, taps
    return "flagged", Counter(), taps


@dataclass
class Score:
    clip_id: str
    condition: str
    language: str
    system: str
    parser: str
    transcribed: bool
    item_word_errors: int
    item_words: int
    outcome: str
    correct: bool
    wrong_without_checksum: bool
    taps: int
    tp: int
    fp: int
    fn: int
    stt_ms: float | None
    parse_ms: float
    extra: dict = field(default_factory=dict)
    parser_tp: int = 0
    parser_fp: int = 0
    parser_fn: int = 0


def score_clip(clip: Clip, line: ScriptLine, truth: tuple[Counter, int], text: str | None, system: str, parser: str,
               stt_ms: float | None, cat: Catalogue, keys: set[str]) -> Score:
    items, total = truth
    hyp = text or ""
    e, n = item_word_errors(line.say, hyp, keys)
    t = time.perf_counter()
    LAST["ms"], LAST["late"] = None, False
    # "combined" is the app's parser: the rule parser's lines plus what the model adds (task 34a).
    lines, used, answered = (capture.parse_answered(hyp, use_llm=parser == "combined", catalogue=cat) if hyp
                             else ([], parser, False))
    parse_ms = (time.perf_counter() - t) * 1000
    if parser == "combined" and LAST["ms"] is not None:  # the model call as first measured, never the cache lookup
        deadline = get_settings().llm_timeout_s * 1000
        parse_ms = max(parse_ms, deadline if LAST["late"] else LAST["ms"])
    first: Counter = Counter()
    for ln in lines:
        first[ln.candidates[0]] += ln.qty
    outcome, bill, taps = settle(lines, total * 100, items, cat)
    ptp = sum(min(first[k], items[k]) for k in items)
    parser_counts = (ptp, sum(first.values()) - ptp, sum(items.values()) - ptp)
    tp = fp = 0
    if outcome != "flagged":
        tp = sum(min(bill[k], items[k]) for k in set(bill) | set(items))
        fp = sum(max(0, bill[k] - items[k]) for k in bill)
    fn = sum(items.values()) - tp
    return Score(clip.clip_id, clip.condition, line.language, system, parser, bool(hyp), e, n, outcome,
                 outcome != "flagged" and bill == items, bool(first) and first != items, taps, tp, fp, fn, stt_ms,
                 parse_ms, {"parser_used": used, "model_answered": answered}, *parser_counts)


def prf(tp: int, fp: int, fn: int) -> tuple[float, float, float]:
    p = tp / (tp + fp) if tp + fp else 0.0
    r = tp / (tp + fn) if tp + fn else 0.0
    return round(p, 3), round(r, 3), round(2 * p * r / (p + r), 3) if p + r else 0.0


def aggregate(rows: list[Score]) -> dict:
    n = len(rows)
    p, r, f1 = prf(*(sum(getattr(x, k) for x in rows) for k in ("tp", "fp", "fn")))
    pp, pr, pf1 = prf(*(sum(getattr(x, k) for x in rows) for k in ("parser_tp", "parser_fp", "parser_fn")))
    words = sum(x.item_words for x in rows)
    stt = [x.stt_ms for x in rows if x.stt_ms is not None]
    parse = [x.parse_ms for x in rows]
    total = [x.stt_ms + x.parse_ms for x in rows if x.stt_ms is not None]
    saved = [x for x in rows if x.outcome != "flagged"]
    return {
        "clips": n,
        "no_transcript": sum(1 for x in rows if not x.transcribed),
        "item_word_error_rate": round(sum(x.item_word_errors for x in rows) / words, 3) if words else None,
        "parser_only_precision": pp, "parser_only_recall": pr, "parser_only_f1": pf1,
        "item_precision": p, "item_recall": r, "item_f1": f1,
        "saved_auto_correct": sum(1 for x in rows if x.outcome == "auto" and x.correct),
        "saved_after_taps_correct": sum(1 for x in rows if x.outcome == "after_taps" and x.correct),
        "saved_silently_wrong_with_checksum": sum(1 for x in rows if x.outcome == "auto" and not x.correct),
        "saved_wrong_after_taps": sum(1 for x in rows if x.outcome == "after_taps" and not x.correct),
        "flagged_for_owner": sum(1 for x in rows if x.outcome == "flagged"),
        "wrong_without_checksum": sum(1 for x in rows if x.wrong_without_checksum),
        "empty_parse": sum(1 for x in rows if x.transcribed and x.parser_tp + x.parser_fp == 0),
        "taps_per_saved_sale": (round(sum(x.taps for x in saved) / len(saved), 2) if saved else None),
        "stt_completed": len(stt),
        "stt_latency_ms_p50": percentile(stt, 50), "stt_latency_ms_p95": percentile(stt, 95),
        "parse_latency_ms_p50": percentile(parse, 50), "parse_latency_ms_p95": percentile(parse, 95),
        "total_latency_ms_p50": percentile(total, 50), "total_latency_ms_p95": percentile(total, 95),
    }


def script_text_eval(use_llm: bool = False) -> dict:
    """The parser on the words the script says (a perfect transcript, no audio): the parser's ceiling.

    Text only, so it runs before any clip is recorded. It measures the parser and the catalogue's names, not speech.
    """
    truth, script = load_truth(), load_script()
    cat, _ = production_catalogue()
    keys = item_word_keys(cat)
    out: dict = {"source": "team_script_text", "label": f"parser on the {len(script)} team-written clip lines, "
                 "text only (a perfect transcript; no speech, not real shop counters)", "lines": len(script),
                 "parsers": {}}
    for parser in (["rules", "combined"] if use_llm else ["rules"]):
        rows = [score_clip(Clip(cid, "", ln.condition, Path()), ln, truth[cid], ln.say, "script_text", parser, None,
                           cat, keys) for cid, ln in script.items()]
        agg = aggregate(rows)
        for k in [k for k in agg if "latency" in k and k.startswith(("stt", "total"))] + ["item_word_error_rate",
                                                                                          "no_transcript"]:
            agg.pop(k)
        agg["by_language"] = {lang: {k: v for k, v in aggregate([r for r in rows if r.language == lang]).items()
                                     if k in ("clips", "item_f1", "saved_auto_correct", "saved_after_taps_correct",
                                              "saved_silently_wrong_with_checksum", "flagged_for_owner")}
                              for lang in dict.fromkeys(r.language for r in rows)}
        if parser == "combined":  # lines the model answered; on the rest the rules worked alone, as in the app
            agg["answered_by_llm"] = sum(1 for r in rows if r.extra.get("model_answered"))
        out["parsers"][parser] = agg
    return out


def pending(reason: str = PENDING) -> dict:
    return {"status": "pending", "note": reason, "source": "measured_team_clips", "clips": 0}


def run(folder: Path | None, transcriber: Transcriber | None, *, use_llm: bool = False,
        store: Store | None = None, decoder: Callable[[Path], bytes] = decode) -> dict:
    """Score every clip in `folder`. `transcriber` None = cached transcripts only (no Sarvam calls)."""
    if folder is None or not folder.is_dir():
        return pending()
    clips, skipped = find_clips(folder)
    if not clips:
        return {**pending(), "skipped_files": skipped}
    truth, script = load_truth(), load_script()
    device = load_device_text(folder)
    cat, terms = production_catalogue()
    keys = item_word_keys(cat)
    store = store or Store("sarvam_clips")
    missing = [c.clip_id for c in clips if c.clip_id not in truth or c.clip_id not in script]
    unknown = sorted({i for c in clips if c.clip_id in truth for i in truth[c.clip_id][0] if i not in cat.by_id})
    if unknown:
        raise ValueError(f"clips_truth.csv has ids outside the catalogue: {unknown}")
    clips = [c for c in clips if c.clip_id not in missing]
    parsers = ["rules", "combined"] if use_llm else ["rules"]
    rows: list[Score] = []
    errors: list[str] = []
    live_calls = 0
    for c in clips:
        line = script[c.clip_id]
        texts: dict[str, tuple[str | None, float | None]] = {}
        if c.clip_id in device:
            texts["on_device"] = (device[c.clip_id], None)
        pcm: bytes | None = None
        audio_sha = hashlib.sha256(c.path.read_bytes()).hexdigest()
        lang = LANG_CODE.get(line.language, "hi")
        for system, with_terms in (("sarvam_keyterms", True), ("sarvam_no_keyterms", False)):
            k = key("sarvam", get_settings().sarvam_ws_url, "saaras:v4", "codemix", "vad", RATE, lang,
                    terms if with_terms else None, audio_sha)
            hit = store.get(k)
            if hit is not None:
                texts[system] = (hit["v"]["text"], hit["v"]["ms"])
                continue
            if transcriber is None:
                texts[system] = (None, None)
                errors.append(f"{c.clip_id} {system}: not cached and --offline")
                continue
            try:
                pcm = pcm if pcm is not None else decoder(c.path)
                live_calls += 1
                text, ms = transcriber(pcm, terms if with_terms else None, lang)
                if text.strip():  # an empty answer may be a silent failure: not cached, retried next run
                    store.put(k, {"text": text, "ms": None if ms is None else round(ms, 1)}, ms or 0.0)
                else:
                    errors.append(f"{c.clip_id} {system}: empty transcript")
                texts[system] = (text, ms if text.strip() else None)
            except (SarvamError, OSError, RuntimeError, subprocess.CalledProcessError) as e:
                texts[system] = (None, None)
                errors.append(f"{c.clip_id} {system}: {type(e).__name__} {getattr(e, 'code', '')}".strip())
        for system, (text, ms) in texts.items():
            for parser in parsers:
                rows.append(score_clip(c, line, truth[c.clip_id], text, system, parser, ms, cat, keys))
    out: dict = {"status": "measured", "source": "measured_team_clips", "clips": len(clips),
                 "keyterms_sha256": key(terms)[:16], "on_device_text_available": sum(1 for c in clips if c.clip_id in device),
                 "label": LABEL.format(n=len(clips)), "skipped_files": skipped, "missing_truth": missing,
                 "errors": errors, "sarvam_live_calls_this_run": live_calls, "keyterms": len(terms),
                 "catalogue_items": len(cat.items), "systems": {}}
    for system in dict.fromkeys(r.system for r in rows):
        for parser in parsers:
            sel = [r for r in rows if r.system == system and r.parser == parser]
            if not sel:
                continue
            out["systems"][f"{system}+{parser}"] = {
                "all": {**aggregate(sel), "errors": sum(1 for e in errors if e.split(" ")[1].rstrip(":") == system)},
                "by_condition": {cond: aggregate([r for r in sel if r.condition == cond])
                                 for cond in ("quiet", "noisy") if any(r.condition == cond for r in sel)},
                "by_language": {lang: aggregate([r for r in sel if r.language == lang])
                                for lang in dict.fromkeys(r.language for r in sel)},
            }
    out["per_clip"] = [{k: v for k, v in r.__dict__.items() if k != "extra"} for r in rows]
    return out


def clips_dir() -> Path | None:
    d = get_settings().speech_clips_dir.strip()
    return Path(d).expanduser() if d else None


def main(folder: Path | None, use_llm: bool, offline: bool) -> dict:
    s = get_settings()
    transcriber = None if offline or not s.sarvam_api_key else sarvam_transcriber(s.sarvam_api_key, s.sarvam_ws_url)
    if use_llm:
        with cached_llm(Store("nim_capture"), []):
            res = run(folder, transcriber, use_llm=True)
    else:
        res = run(folder, transcriber)
    if res["status"] == "measured" and transcriber is None and not offline:
        res["errors"].insert(0, "SARVAM_API_KEY is not set: only cached transcripts were used")
    RESULTS.mkdir(parents=True, exist_ok=True)
    (RESULTS / "speech_results.json").write_text(json.dumps(res, indent=2, ensure_ascii=False) + "\n")
    return res


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--clips", type=Path, default=None, help="default: SPEECH_CLIPS_DIR from backend/.env")
    ap.add_argument("--llm", action="store_true", help="also score the NIM parser (needs NVIDIA_API_KEY)")
    ap.add_argument("--offline", action="store_true", help="cached transcripts only; never call Sarvam")
    a = ap.parse_args()
    r = main(a.clips or clips_dir(), a.llm, a.offline)
    print(json.dumps({k: v for k, v in r.items() if k != "per_clip"}, indent=2, ensure_ascii=False))
