# Task 31b PR review decision (12 Dec)

One Codex pass on the staged diff (`2026-12-12-p31b-pr-codex.md`), blockers only, as the coordinator asked. No
reviewer subagent: Codex answered. Codex checked the Blueprint and the settings validator itself, including the
precedence of the `.env` file and blank OS variables, and raised two P1s.

1. **Render redeploys overlap two instances** (each with its own event hub and worker). **Taken.** `render.yaml` sets
   `autoDeployTrigger: off` (checked against Render's Blueprint spec). DEPLOY.md §2b and ADR-039 say to deploy by hand
   outside the demo, then reload the dashboard and restart the apps. Cross-instance delivery is the ARCHITECTURE §13
   scale path, too big for this task.
2. **The demo code signs in any enabled account, not only synthetic tenants.** **Recorded, not fixed here.** This
   is pre-existing behaviour in `app/api/auth.py`, and this PR doesn't change it. The shared database holds only the
   synthetic demo tenant. It is listed as open in ADR-039 and in PROGRESS. The validator point (a blank `DEMO_OTP`
   restores `123456` over a custom `.env` value) only matters on a laptop with both set. On Render or Azure there is no
   `.env`, and `123456` is the chosen code.
