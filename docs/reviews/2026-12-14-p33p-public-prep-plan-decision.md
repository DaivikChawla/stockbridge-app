# p33p plan decision (14 Dec)

Reviews of `2026-12-14-p33p-public-prep-plan.md`:
- Codex: `2026-12-14-p33p-plan-codex.md`.
- Gemini: no answer. Headless `agy` refused a command permission (same as p36), recorded in `2026-12-14-p33p-plan-gemini.md`. An independent reviewer in the session covered the same question before the build (ordering, gaps in the checks, commit identity); its points are folded in below.

## Taken
- **Checks failed open** (Codex, high). Block A now runs in a subshell, prints `ok:` or `STOP` per check, and makes the local commit only when every check passed. A negative test with a planted NIM key, a Postgres URL with a password, a Gmail address, a model version name, `backend/.env` and `google-services.json` stopped on each.
- **Count compare can hide a swap** (Codex). The last check diffs the list of files on disk against `git ls-files`, not counts.
- **Commit identity.** Step 6 set only the name, so the global email would have gone into the public commit. Now `Team Terra` with the GitHub noreply address; the dry run shows author and committer.
- **Supabase project ref** in `docs/DEPLOY.md` and PROGRESS.md (Codex). Not a secret (RLS on, anon revoked), but removed from the docs: it is cheap to do.
- **Clip-script timing** (Codex). The 16 of 30 was measured with the 2 s timeout of 13 Dec; the README says so.
- **"Delivered during the year" was wrong scope** (Codex). The row now says "leaving out the made-up opening stock", the REPORT's own wording.
- **Reproducibility** (Codex). The calibrated backtest's own command is in the README with `--seeds 6` (the reported run); `backend/evals/README.md` said 10 seeds and 30 minutes, now 6 seeds and about 75 minutes with 8 jobs (`backtest_calibrated.json`).
- **Lyzr needs `LYZR_AGENT_ID` too** (Codex). Wording fixed.
- **Model ids and emails.** The pattern for "Gemini 4 ..." style names was missing; the final check catches it. The two 4 Dec research transcripts are dropped in the copy, not rewritten.

## Not taken
- **Keep a line saying recorded speech is still unevaluated** (Codex). The task and the team's pitch rule say pitch material never lists weaknesses; REPORT.md keeps its honest "pending" section, and the README links to it.
- **Same-day delivery, handling cost and owner-request load in the README** (Codex). These are in REPORT.md's "Read with care", linked from the new section ("how moves, owners and costs are modelled is in REPORT.md"). Labelled, not listed as weaknesses.
- **Deck wording "excluding simulated opening stock"** (Codex). The deck is final (task 38); not changed here. Reported to the parent.
- **Verify the live demo is isolated and restrict reset** (Codex). Outside a docs task, and the Simulated OTP sign-in is the deliberate judge path (ADR-042). Reported as a decision for Daivik.
- **Footage and video privacy** (Codex): real UPI notifications in the demo video. Not in the repo (footage is git-ignored); reported to the parent as a reminder for whoever cuts the video.
