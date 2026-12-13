# p33p plan: get the clean public copy ready (no repo created, nothing pushed)

Branch `p33p-public-prep`. Docs only. ADR-041, `docs/submission/PUBLIC_REPO.md`.

## 1. Pitch text matches deck slide 1
- `README.md` line 3 and the Description in `PUBLIC_REPO.md` (table and `gh repo create`) use the deck slide 1 sentence: "An AI agent that tracks kirana stock just by listening at the counter, and moves stock that would expire unsold to a nearby shop that can sell it in time." Description measured with `wc -c` (under 350).

## 2. README numbers against `backend/evals/results/REPORT.md`
- Capture bullet: "1 (rules) or 2 (LLM) were still saved wrong" becomes 0 of 224 for both (REPORT, task 36).
- Clip-script table: rules 23 / 0 / 7, the app 23 + 1 / 0 / 6, model answered 16 of 30, 4 s timeout (was 21 / 22, 2 s). The sentence that lists parser misses is cut to "the checksum flagged the rest".
- English paragraph: its own latency (p50 1,153 ms, p95 2,083 ms); the mixed-run latency goes on the mixed table.
- New section: calibrated distributor backtest, 200 shops on 6 routes, 365 days, 6 seeds (Synthetic): expired stock ₹24.9 lakh to ₹0.95 lakh a year, -96%, labelled as the figure without the made-up opening stock; with it ₹32.5 lakh to ₹2.0 lakh, -94%; stock-outs -17%. No "read with care" caveats copied (REPORT keeps them).
- Tests: 576 collected (`uv run pytest --collect-only -q`, 14 Dec), replacing "427 (11 Dec)".

## 3. No limitations in pitch-facing README sections
- Delete the "Real speech (team-recorded clips) ... pending" subsection (REPORT keeps its own).
- Lyzr: "optional, switched on by `LYZR_API_KEY`", without claiming a live run and without "not yet run live".
- Architecture: drop "(Today one agent worker runs the claimed cycles one after another.)".
- Labels stay ("Synthetic", "indicative" GST fields, "Simulated").
- The 4 placeholders stay as they are.

## 4. Private details and AGENTS.md §8 in tracked docs
- Redact Daivik's two personal Gmail addresses (PROGRESS.md, playbook/LAPTOP_SETUP.md, one review transcript).
- Replace versioned AI model identifiers of the build tools in hand-written docs (PROGRESS.md, design/v2/final/PROMPT.md, review decision files) with tool names. The NIM runtime model id stays: it is product configuration needed to reproduce the evals.
- The two 4 Dec design-prompt research transcripts are full of model ids; the staging commands drop them (the decision file that summarises them stays). `.claude/agents/prompt-runner.md` is agent configuration, not edited here; the staging step scrubs its two model mentions in the copy.

## 5. PUBLIC_REPO.md process fixes
- Commit identity: step 6 sets `user.email` to the GitHub noreply address, so no personal email lands in the public commit.
- The Homingo-link check ignores lines that name it on purpose and the new repo name.
- gitleaks: install line plus a grep fallback; record whether the local test URLs need a `.gitleaks.toml`.
- Extra file check: local.properties, keystore.properties, `*credentials*.json`, .npmrc, .netrc, .vercel/.
- After the commit: compare committed file count to the archive count (catches `.venv` from step 5).
- A "Dry run, 14 Dec" section with results, size and file count.

## 6. Dry run
`git archive` of the branch head into `/private/tmp/claude-501/s/501322847688/scratchpad/public-stage`, then run PUBLIC_REPO.md's own command block (OUT set to the scratch folder, step 0 skipped, stopped before `gh`), `git init` and one local commit, no remote. Fix what it finds, re-stage once.

## 7. Process
Second opinion on this plan and on the diff, PROGRESS entry, rebase on main, docs-only PR. No gh repo create, no push anywhere public.
