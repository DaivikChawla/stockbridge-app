# p15 plan: second-opinion decision

Plan: `2026-11-27-p15-plan.md`. Question asked: "Does this agent clearly meet the booklet definition (plans, acts in external systems, memory, recovers, human approval)? What would a skeptical AI judge poke at?"

- **Codex:** usage limit until 26 Dec (`2026-11-27-p15-plan-codex.md`).
- **agy:** no output; headless mode denied a tool (`2026-11-27-p15-plan-gemini.md`).
- **Fallback:** a fresh reviewer subagent with no context from this session, as in p14. It returned 12 points.

## Accepted
| # | Point | Change |
|---|---|---|
| 2 | A reservation can race a sale between the ask and the approval | The reservation is a conditional update (`qty - reserved_qty >= n`). If it fails, the move is `cancelled` with `offer_changed`, the trace says so, and the lot goes back to the planner. |
| 3 | The solve should not hold the route lock | The worker loads the twin and solves outside the lock, then takes the lock and re-checks lot versions. If they changed, it solves again (up to 3 tries). Events come from outbox rows in the same transaction (p13), so a crash after the commit loses nothing. Restart test: an expired lease on a `running` cycle is reclaimed. |
| 4 | Several processes | Every agent write takes the route row lock (`FOR UPDATE`) as well as the asyncio lock. One API process is a demo constraint (already in ARCHITECTURE §13). |
| 5 | Lot resolution can loop | Rounds are capped at 4; after that the cycle is `done` with "no answer, try next week". Lots resolve by lot across rounds. Tests check that approved ≤ the holder's yes and ≤ each receiver's yes. |
| 6 | Budget overspend | Spending is a conditional update at approval (`spent + x <= budget`); a miss cancels that move (`offer_changed`). Reorder send checks the same column. The weekly reset is noted as a follow-up. |
| 7 | Privacy of the trace | Cycle detail, trace and `agent.step` are office-only (projection already blocks shops). A shop reads only its own requests. Test: a shop token gets 404 on the cycle, and request messages never name another shop's sales. |
| 8 | Memory looks thin; mis-tap blocks 14 days | Trace lines show memory changing the plan ("Not offering Bournvita to Arora: remembered…"). The shop's own owner can "forget" a row, as well as the admin. Each memory row keeps the request it came from. |
| 9 | Simulated steps must say so | Every simulated step (WhatsApp, Tally export) has "(Simulated)" in the trace text and the audit row. |
| 10 | A failed stop silently changes a route | Moves that still sell in time are moved to the next visit day; a `move.updated` event tells both shops and the trace names them. Moves that would now expire are cancelled, the reservation is released and the drafts are voided. Nothing new commits without fresh yeses: the lot goes back to the planner and new requests are asked. |
| 11 | Double reminders | `reminded_at` and `whatsapp_at` are set in the same transaction as the trace line, and the sweep only picks rows where they are null. The sweep endpoint is admin-only, and its `now` override works only in demo mode. |

## Rejected or deferred
| # | Point | Why |
|---|---|---|
| 1 | Give the LLM a decision in the cycle | Deliberate: money and stock decisions stay in code (hard rules, CP-SAT) so they can be audited and tested. The LLM already does the counter parse (p14). The owner's message is a message key with parameters, rendered in en/hi/pa by the apps. A bounded LLM role (explaining a refusal in the owner's language, with the template as fallback) is a candidate for prompt 16 or 29. |
| 9 | Log of FCM delivery | Push is p13's dispatcher (data-only, recipients read at send time). There is no Firebase project yet, so there is nothing real to log. Deferred to when FCM is live. |
| 12 | Split the PR | Parv asked for the whole prompt in one autonomous run. Built in priority order (cycles, memory, recovery, approvals, then documents, reorder, khata) so a usage stop leaves the A-criteria done. The benchmark asserts the prompt's 2 s on the planner call and the PR reports the measured number. |
