# p28 plan decision (autopilot: second-opinion replaces human approval)

Reviews:
- Codex, `CODEX_MODEL=gpt-6.2-sol`: `2026-12-05-p28-plan-codex.md`.
- Gemini, via `agy`: `2026-12-05-p28-plan-gemini.md`. The first run was refused because headless mode denied a shell command. The re-run had no commands, with the plan and the backend diff piped in.
- An internal advisor pass before both.

## Both agreed (taken)
- **"Only N" needs the accepted quantity on the request.** Taken. `RequestOut` gets `accepted_qty` and `answered_at` from the Answer row, so approvals come from records, not trace times.
- **A simulated answer must stay labelled after the sheet closes.** Taken:
  - `RequestOut.simulated` is true when the answer's user is not a shop owner;
  - the stamps and approval rows carry a Simulated tag;
  - the `commit` line reads "Both answers are in (Simulated from the dashboard)" instead of "Both owners said yes";
  - the `move.approved` audit and the `done` line say so.

  Tests: `tests/test_demo_answer.py`.
- **Simulated answers are not the owner's consent.** Taken: the Answer and the audit name the admin, and no answer-time habit is learnt. `answer_minutes` counts only owners' answers.
- **"Not asked again" counts lots, not owners.** Taken: it is counted as distinct lots per round, and the copy says "yes carried forward, not asked again".
- **Refusal copy:** never "0 can sell". It shows days left, the van's lead days and the minimum selling days from `twin.policy`.
- **Landing:** admins land on the Route book (`/agent`); the accountant stays on the overview, because the accountant gets no trace and no at-risk list. The overview's Run agent becomes a link to the book, so there is one Run agent. The login redirect and the smoke test are updated.
- **Rupees vs paise:** `at_risk.value_at_risk` is in rupees, so it is multiplied by 100. `/lots` units use `min(unsold_before_expiry, qty − reserved_qty)` to match the value.

## One reviewer only
- **Codex: rename "Kept from expiry" to an approved-value figure.** Taken as "Approved to move" (value at our price on approved moves). "Going to brand claims" replaces "Claim drafted".
- **Codex: the e2e must assert answer and route families separately, and a live update on an open book.** Taken. The families are detect, refuse, plan, ask, answer, remember, re-plan, commit and route. Playwright answers through the sheet while the book is open and waits for the stamp to land without a reload.
- **Codex: one job at 390 px.** Taken: a stage line on top, then the lots, then the selected carton; the history is below.
- **Gemini: superseded takes share a `move_id`.** Taken: the fold uses the newest non-superseded take request.
- **Gemini: claim slip numbers.** Taken: the slip fetches `GET /v1/documents/{id}` for its number and amount. It doesn't link to the documents page, which doesn't exist until 29.
- **Gemini: stamps are uppercase, weight 800, per `tokens.json`.** Taken (the tokens win over FINAL_DIRECTION). Haldi is never used for text (the warning ink is), and munim red only at 19 px bold or larger.
- **Gemini: the Synthetic tag on the book.** Taken.
- **Gemini: fold Approvals into a tab of the book to keep the nav at five.** Not taken. The prompt asks for an approvals tracker, and the book's own job is the carton. A separate page keeps each page to one job. The nav order puts the book first.
- **Codex: keep simulated declines and caps out of shop memory.** Not taken. They are the agent's memory story, they exist only in the synthetic demo tenant, and the demo reset deletes them. The README lists the new simulation.
- **Codex: label the documents and route made from simulated answers.** Partly taken: the trace and the audit are labelled. The documents and delivery views belong to 29 and the Android track; noted in the PR.

## E2E safety
`e2e/agent.spec.ts` writes, so it refuses to run without `E2E_THROWAWAY_DB=1`. It is run only against a local API on an embedded throwaway Postgres (pgserver on port 55432), never Supabase.
