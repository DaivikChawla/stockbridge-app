# p31a plan decision

Reviewers: Codex (`docs/reviews/2026-12-07-p31-plan-codex.md`). Gemini (agy) returned an empty answer again
(`docs/reviews/2026-12-07-p31-plan-gemini.md`). No fallback reviewer subagent: the parent asked for no helper agents
on this run (weekly usage at 85%). The PR review round asks both CLIs again.

## Taken
1. **Keep the seed's 6/3 split; fix the script** (Codex Q1). The script now says who answers every offer in round 1
   (Manjunatha "Only 3" and the other owners through the dashboard's Simulated "Answer for owners" sheet, Mahaveer
   "No"), because the agent re-plans only when the whole round is final. PRD quantities follow.
   `backend/tests/test_demo_story.py` runs that exact sequence through the API: ₹5,018 at risk, the bread refusal,
   9 = 6 + 3, Manjunatha's budget, Only 3 → New Hira +3 with "already agreed, not asking again", Mahaveer's no
   remembered, commit with credit note, invoices, clearance bill and brand claim. Driver count and owner confirm stay
   covered by `test_delivery_confirm.py`.
2. **Readiness that fails when the database is down** (Codex Q2). `/v1/healthz` stays a liveness check (200 even
   without the database, so App Service doesn't restart a healthy process during a Supabase blip). New
   `GET /v1/readyz` returns 503 without the database; DEPLOY.md and `demo-reset.sh` use it before a demo. DEPLOY.md
   sets `WEBSITES_PORT=8000` and the health check path with `az webapp config set --generic-configurations`.
   CI builds the image and boots it against a Postgres service (one job).
3. **Drill runner fails on skipped DB tests** (Codex Q4). `scripts/run-drills.sh` refuses to run without
   `TEST_DATABASE_URL` and treats any skip as a failure. Device parts (real UPI, handset speech, airplane mode on the
   S24, five timed runs on the deployed stack) are HUMAN in FAILURE_DRILLS.md and the PR.
4. **Reset** (Codex Q3). Reset-twice compares every demo table at a fixed date, minus wall-clock columns and the
   route's `event_seq` (it must keep counting up; asserted). `demo-reset.sh --db` refuses any Supabase URL; rehearsal
   resets go through the locked API. The reset event reaching connected clients is already tested
   (`test_api.py`, realtime tests).

## Not taken
- A test of a queued pre-reset sale on a phone after a reset: the outbox keys are per login and the reset keeps ids;
  listed for the S24 rehearsal rather than built now (usage).
