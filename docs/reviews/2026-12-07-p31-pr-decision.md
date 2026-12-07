# p31a PR review decision

Codex: `2026-12-07-p31-pr-codex.md`. Gemini (agy): empty answer again (`2026-12-07-p31-pr-gemini.md`); no fallback
subagent (the parent asked for none on this run).

| # | Finding | Decision |
|---|---|---|
| 1 | P1 consent: DEPLOY.md said "mic indicator on" while the script starts paused | **Fixed.** DEPLOY.md §5 and DEMO_SCRIPT: the owner checks the consents in Settings on the S24, Auto paused, resumes only after the customer agrees, paused again after the counter beat. The seeded consents are the demo owners' own (synthetic shops). |
| 2 | P1 money: a Simulated bill could be added for a basket whose real alert is still on its way | **Fixed in the script.** Ask whether the UPI was sent; if yes, wait for the real alert (reconcile after the demo if it never lands); the Simulated demo line only when no transfer was made. |
| 3 | P2 round 2 cues only New Hira; Raghavendra's offer would stall the hand-off | **Fixed.** The 2:10 beat answers every round-2 offer on the sheet. |
| 4 | P2 the outbox recovery line needs 2 minutes; F6 is 35 s; clock skew | **Documented.** F6 cues the dashboard's sale line; FAILURE_DRILLS says the line marks a delayed arrival and that a fast phone clock can show a false one. A client flag for outbox replays is a follow-up (Android + API). |
| 5 | P2 `COPY . .` relies on exclusions | **Fixed.** The Dockerfile copies an allow-list of runtime folders; `.dockerignore` stays as a second guard. CI's `image` job builds and boots it. |

## Parent's round (Codex, `2026-12-07-2026-12-07-p31-parent-codex.md`)
1. Reset/seed target: **fixed.** `check_demo_target` runs before any delete: the demo tenant must be `is_synthetic`; a first seed refuses a database with a real tenant. Seed CLI and `demo-reset.sh --db` need `DEMO_MODE=true`. DEPLOY.md §1 seeds only the first time, guarded. Tests in `test_demo_story.py`.
2. API reset: **fixed.** 409 `not_a_demo_database` before any delete; `DEMO_RESET_ENABLED` (default off) required besides `DEMO_MODE`.
3. Image credentials: **fixed.** Recursive `.dockerignore`; JSON allowed only for eval results and message templates; CI plants decoys and fails if any reaches the image; DEPLOY.md builds from `git archive` of one commit.
4. Consent: **fixed.** `shouldAutoStart` never starts from Off; `SignedOut` is no longer a restartable stop. DEMO_SCRIPT starts in Manual, Start after the customer's yes, Stop after "Saved ₹30".
5. F8: **fixed.** Seeded `Sri Venkateshwara Provisions` (helper-scoped, not onboarded, no consents, outside the twin); DEMO_SCRIPT F8 uses it.
