# p33p PR decision (14 Dec)

Review of `git diff main...HEAD`: Codex, `2026-12-14-p33p-pr-codex.md`. Gemini was not asked again: headless `agy` refused a command permission on the plan, the same as in p36.

## Taken
- **P0: block B could push the private repo** if its `cd` failed, because `gh repo create --source . --push` would use the current checkout. Block B now runs in bash with `set -e`, and refuses unless it is inside the stage, the stage has one commit and no remote, and that commit is the one block A recorded as approved. A dry-run stage is never approved. Tested: on the rehearsal stage block B stopped before `gh` was called.
- **P1: block A could go on after a failed step.** Each export, scrub and git step now dies on failure; `check` treats an exit status above 1 as a failure as well as any output; `OUT` must be absolute and outside the repo; outside a dry run it must be on a clean main.
- **P1: the commit could differ from what was checked.** The build runs on a throwaway copy of `backend/` with `uv sync --locked`, so nothing in the stage changes. After the commit: the file list matches `git ls-files`, `git status --porcelain --ignored` is empty (same bytes), and the author and committer are asserted from the commit. Git identity environment variables are unset first, and the `gh api` lookups must return values.
- **P1: allowlists too wide.** The gitleaks allowlist is now that one test file AND that exact line shape (tested: the same line in another file is still reported). The pattern-grep filter allows only the three exact local URLs in their own files (tested: a password URL in the same CI file is still caught). The email check also reads the deck's .pptx XML.
- **Placeholders in the deck.** The check now covers `docs/submission/deck/deck.html`, which still holds 3 (video, apps, code).
- **P2 wording.** Latencies say they are from the first, uncached call (the 14 Dec runs replayed cached answers); the English rule-parser line includes its 1 wrong bill after a tap; ₹22.2 lakh is labelled shops and distributor together, after clearance discounts and before handling costs; the conservative run command says 3 seeds, as reported.
- My own find: an interactive zsh does not accept pasted `#` comments, which broke the function definitions. Both blocks run through `bash <<'BLOCK'`; tested by sourcing block A from `zsh -i`.

## Not taken
- **Restore a "recorded speech pending" line** (P2). The task and the pitch rule: no weaknesses in pitch material. REPORT.md keeps its section.
- **Deck −96% qualifier** (P2). The deck is final (task 38); reported to the parent.
- **Demo isolation and reset** (P1). Not a docs change; the Simulated OTP sign-in is the deliberate judge path (ADR-042). Reported for Daivik.
- **Use `mktemp` for OUT.** A fixed, named folder is easier for Daivik to look through before block B; block A now requires it to be absolute and outside the repo, and wipes it first.
