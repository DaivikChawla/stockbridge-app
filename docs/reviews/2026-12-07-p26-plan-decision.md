# Plan decision: p26 delivery confirm (7 Dec)

Reviewers: Codex (`2026-12-07-p26-plan-codex.md`) and Gemini through agy (`2026-12-07-p26-plan-gemini.md`; the first run tried tools and was refused, the second answered from the plan text only). This review replaces the human plan approval (ADR-022).

## Taken
| Point | Who | Change to the plan |
|---|---|---|
| The driver must never receive the owner code | both (P0) | `/count` returns no code. Only the shop's owner reads it (`GET /shops/{id}/deliveries`). The code is bound to one submission (HMAC over the submission's delivery ids), dies when that submission is answered or superseded, and the driver gets 5 wrong tries per stop per 10 minutes (in-process, ADR-010 single instance, like the OTP limiter). |
| Count, answer and fail run under the route lock, recheck state, one commit | both (P0) | All three go through `route_write`; the stop and moves are re-read `FOR UPDATE`; the answer needs `submitted` deliveries for the stop's legs, else 409 `not_waiting`. |
| Drop before pick-up | Gemini P0, Codex P0 | A drop count needs the move `picked_up` (409 `not_picked_up`). |
| `discrepancy` and `delivered` count as a done drop in rebuilds | Gemini P0 | Leg state from the move: pick-up done once `picked_up`/`delivered`/`discrepancy`; drop done once `delivered`/`discrepancy`. |
| Answers and counts survive a rebuild | Codex P0 | Deliveries are found by leg (move id + action), not by stop id; `awaiting_owner` is carried by the c4 leg map. A pick-up leg is listed on a day only while the move is `approved` or when that day already holds the leg. |
| Failed drop with stock in the van | Codex P0 | `fail_stop` also stages `picked_up` moves (the drop leg only) and asks both owners, as c3 does; `settle_reschedule` accepts `picked_up`; the units stay in transit on the dashboard until then. A No keeps them "in the van, the office decides" (same as c3's No). |
| Re-count after submit | Gemini P0 | `/count` is allowed while `awaiting_owner`: the old deliveries become `superseded`, a new code is made. |
| Zero picked: cancel before status changes | Gemini, Codex P1 | `cancel_move` runs while the move is still `approved`, so reservation, budget and drafts are released. |
| Short pick-up releases budget | Codex P1 | The receiver's week spend drops by the missing units. Drafts keep the approved count with a trace line and the dashboard flag; the accountant revises (they are drafts). |
| `/fail` checks the plan's driver; `/fail` while `awaiting_owner` | Codex P0, Gemini P1 | Both added: the submitted deliveries become `superseded`. |
| Minimal event payloads | Codex P1 | Delivery events carry stop, shop, status, version and per-line move id, item, name, count, batch. No lot ids, no other shop. The code is never in an event. |
| Papers per stop, not per document | Codex P2 | Migration 0009 adds `delivery.paper_ids` (JSONB) instead of `document.handed_over_at`: a clearance bill handed over at the pick-up is not marked at the drop. |
| Outbox: rejected writes are shown | Gemini P1, Codex P1 | `plan_changed` and other 4xx end as Failed in the outbox (existing classifier); the stop and day end show "Not sent: the route changed" with Count again. |
| Owner list shows only waiting counts | Gemini P2 | `GET /shops/{id}/deliveries` lists `submitted` only. |
| Downgrade with `owner_refused` rows | Gemini P2 | Downgrade rewrites them to `other` first. |
| Stop screen moves to done when the owner confirms elsewhere | Gemini P2 | The stop screen is driven by the plan's stop status (`stop.confirmed` re-reads), not by local state. |

## Not taken (and why)
| Point | Why |
|---|---|
| Persist the code attempt counter in Postgres (Gemini P1) | One API instance (ADR-010); same as the OTP limiter. A restart resets 5 tries, still 1 in 2,000 per window. |
| Ask both owners before a short pick-up changes the drop count (Codex P1) | No day, stop or shop changes. The receiver's owner confirms the real count at their door with their own tap; that is the approval. |
| Driver views the PDF (prompt item 4) | The driver never sees prices (AGENTS.md §5, ADR-032). The driver sees type and number and ticks it handed over; the owner opens the PDF on the confirm screen in the shop app (existing draft viewer). |
| Reschedule Yes/No card in the shop app (Codex P1) | It is c3's A-track leftover and not in this task's row. Refused and failed stops use the c3 flow as it is; owners answer from the dashboard's Simulated panel until a task builds the card. Flagged for the parent. |
| Assigned-driver scope on the live delivery socket (Codex P1) | Pre-existing stream rule, same as `route.updated`; noted for the parent. |

Plan approved with these changes.
