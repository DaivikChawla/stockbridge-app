# Evals

Every number the team quotes comes from here, with its source: **synthetic simulation**, **team-written script
text**, or **measured on N team-recorded clips (not real shop counters)**. Results: `results/REPORT.md` (for people)
and `results/evals.json` (for the dashboard's Impact and Evals page).

## One command

From `backend/`:

```bash
uv run python -m evals.report
```

It runs the synthetic capture eval (rule parser, and the LLM parser when `NVIDIA_API_KEY` is set), the parsers on
the clip-script text, the speech eval on the team clips (when `SPEECH_CLIPS_DIR` is set), and the backtest
(40 shops, 90 days, 5 seeds). About a minute without new model calls.

## The calibrated distributor backtest (about 65 minutes with 8 jobs)

Not part of the one command. It runs a 200-shop distributor (six routes of 33-34 shops) for a year, in a world whose
inputs were set so that, without the agent, expired stock is about 2% of sales (an industry estimate; see
`backtest.py`'s docstring and REPORT.md):

```bash
uv run python -m evals.backtest --world calibrated --shops 200 --days 365 --seeds 6 --jobs 8   # the reported run (6 seeds)
uv run python -m evals.backtest --world conservative --shops 200 --days 365 --seeds 3 --jobs 8   # low-expiry sensitivity
uv run python -m evals.backtest --calibration-log --jobs 4   # the no-agent runs that chose the inputs
uv run python -m evals.backtest --compare --seeds 5 --jobs 4   # same 40-shop route under 5 rules (seconds)
uv run python -m evals.backtest --compare --world calibrated --days 365 --seeds 3 --jobs 8   # one 34-shop route, a year (about 40 minutes)
uv run python -m evals.report --only backtest                 # rebuild REPORT.md from the saved results
```

Other options: `--route-shops` (most shops per route), `--baseline-only` with `--set key=value` to try a world's
inputs without the agent, `--out` for the JSON. With no options it is the legacy 40 x 90 x 5 run.

## After recording the clips (Parv, once)

1. Put the clips in the private folder, named as in `docs/field/recording_protocol.md`
   (`c01_P_noisy.m4a` … `c30_A_quiet.m4a`). Optional: `device_text.csv` (`clip_id,text`) in the same folder with
   what the phone's on-device recogniser wrote for each clip.
2. In `backend/.env`: `SPEECH_CLIPS_DIR=/path/to/the/clips` (and `SARVAM_API_KEY`, already there).
3. Run the one command, refreshing only the speech parts (keeps the committed synthetic results as they are):

   ```bash
   uv run python -m evals.report --only speech
   ```

4. Read `results/REPORT.md`, update the README Results from it, and commit `evals/results/` (never the clips).

**Sarvam calls:** exactly **2 per clip** (with and without keyterms), so **60 for 30 clips**, each streamed at real-time
pace (about 5 to 10 s a clip, so roughly 5 to 10 minutes in all). Transcripts are cached in `backend/.cache/evals/`
(git-ignored), keyed by the audio file's hash, so running it again makes **0** calls unless a clip changes.
With `NVIDIA_API_KEY` set the LLM parser also reads each transcript: up to 3 NIM calls per clip, cached the same way.
`--offline` never calls Sarvam (cached transcripts only).

Decoding needs `ffmpeg` (`brew install ffmpeg`) or macOS's built-in `afconvert`. Audio is decoded in memory and
streamed; it is never copied into the repo. `results/` gets aggregates and per-clip scores, no transcripts.

## The parts

| File | What | Source label |
|---|---|---|
| `eval_speech.py` | Team clips through on-device text (if given), Sarvam with keyterms, Sarvam without. Item-word error rate, parser-only and end-to-end item F1, bills saved silently wrong with and without the checksum, taps per sale, latency p50/p95. Split by quiet/noisy and language. Also the parsers on the script text (perfect transcript). | measured on N team-recorded clips; team-written script text |
| `eval_capture.py` | 300 seeded synthetic conversations; the rule parser, the app's parser (rules plus what the model adds, since task 34a) and the old model-first parser on the same model answers, each with and without the checksum | synthetic |
| `backtest.py` | 40 simulated shops, 90 days, 5 seeds; no agent vs the agent with the database agent's memory and expiry rules. With `--world calibrated`: a 200-shop distributor for a year, expiry calibrated to about 2% of sales | synthetic |
| `report.py` | Runs all of them; writes REPORT.md and evals.json | |
| `cache.py` | Disk cache for model calls; stores the latency measured on the first, live call | |

## Honesty rules (AGENTS.md §5)

- **Leakage.** Keyterms are what a shop with no sales history gets (the whole catalogue, by item id), never the clip
  truth. The parser gets the whole 44-item catalogue. The catalogue's names were not tuned to the clip script; fix
  names from field notes, never from these lines. It is still a closed-catalogue, scripted test, and the report says
  so. The synthetic capture sentences are built from the parsers' own aliases, so that eval measures parsing and the
  checksum, not recognition.
- **Silent wrong** means saved with no question asked and wrong. A wrong bill after an owner's tap is counted apart.
- **Latency** is measured on the first, networked call (end of speech, from the audio's energy, to the final
  transcript); a cached re-run reuses those numbers and never times the cache.
- **No clips, no numbers.** Until the clips exist the report says "real-clip results pending: no team clips recorded
  yet".
- **Backtest scope.** It runs the same CP-SAT planner and the database agent's rules on the in-memory twin, not
  through Postgres; `tests/test_agent_cycle.py` covers the database agent.
