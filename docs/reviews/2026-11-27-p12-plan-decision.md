# Decision: p12 plan review (2026-11-27)

**Reviewed:** the prompt 12 plan (backend core: Postgres schema, auth, tenancy, catalogue, lots, consent, import, seed, generated contract).
**Reviewers:** Codex CLI ([codex](2026-11-27-p12-plan-codex.md)) and Antigravity CLI ([gemini](2026-11-27-p12-plan-gemini.md)), same question:
"Security and data-model review: tenancy leaks, missing indexes, migration risks, anything that blocks real-time in prompt 13."

**Tooling note:** both ran read-only with the plan passed inline. The review ran during plan mode, so the outputs were saved here after approval.

## Both agree (acted on)
| Point | Change |
|---|---|
| Same phone in two tenants makes OTP login ambiguous | `app_user.phone` is globally unique. The tenancy test uses the same slugs and route names across two distributors, with different phones |
| `user_scope` unique on nullable columns allows duplicates and cross-tenant links | `distributor_id` + composite FKs to user, shop and route; `CHECK (num_nonnulls(shop_id, route_id) = 1)`; partial unique indexes per shape |
| `route_write` must be the outbox seam now, or p13 inherits commits without events | `route_write(route_id, mutate)`: per-route lock on `app.state`, `SELECT … FOR UPDATE`, re-check of the shop's route after the lock, `event_seq` bump and `event` rows in the same transaction, `publish` hook after commit (no-op until p13) |
| Missing indexes on p12/p13 hot paths | Added: shop by route, stock_count by time, request inbox, route_plan by day, stop order, delivery by stop and move, move by proposal and lot, agent_cycle by status, audit by time, sale by shop and time |
| Demo reset races a stock count | Locks every route of the distributor in id order inside one transaction; route rows updated in place; `demo.reset` event per route |

## One reviewer only
| Point | From | Decision |
|---|---|---|
| Role and distributor trusted from a 12 h token | Codex | Accepted: user, role and `disabled_at` are reloaded on every request; a mismatch gives 401 |
| Composite FKs needed on every relationship, including cross-shop rules | Codex | Accepted: every tenant table has `distributor_id`; `sale_line` carries `shop_id` with FKs to the sale and the lot at that shop; a move's source lot must sit at `from_shop_id` |
| `lot` needs a unique identity | Codex | Accepted: `UNIQUE (distributor_id, shop_id, batch_id)`; import and deliveries top up |
| Per-role response schemas instead of hiding fields | Codex | Accepted: separate schemas per audience; privacy tests walk every JSON response for forbidden keys |
| RLS with no policies does not contain an API query that forgets its tenant filter | Codex | Partly accepted: RLS stays as Data API lockdown (plus `REVOKE ALL` from `anon`/`authenticated`); added a SQLAlchemy tenant guard that adds the distributor filter to every ORM select in a request, with a test. Full per-request Postgres RLS with a least-privilege role is a scale seam (ADR-014) |
| Import must be atomic and must not overwrite a shared batch's expiry | Codex, Gemini | Accepted: the whole CSV is validated first; any error returns 422 with row errors and writes nothing; an existing batch with a different expiry or mfg date is a row error |
| Downgrade test only on an isolated database | Codex | Accepted: runs on the test database only |
| Per-row synthetic flag | Codex | Rejected: provenance is tenant-level (`distributor.is_synthetic`, `synthetic: true` on `/me` and `/distributor`, `simulated_upi` on seeded sales), stated in the README |
| Snapshots with `as_of_seq` needed for no-gap resume | Codex | Deferred to prompt 13: `route.event_seq` and `event` exist now, so no schema change is needed |
| `event.type` should not be CHECK-constrained | Gemini | Accepted: free text, validated in code |
| Stock count falsely flagged when only `reserved_qty` changes | Gemini | Accepted: `lot.stock_changed_at` moves only with `qty` |
| Idempotency key replay across shops | Gemini | Accepted: `distributor_id` on the record; `endpoint` is method + concrete path |
| Live consent should be unique, not just indexed | Gemini | Accepted |
| `alembic_version` triggers the Supabase advisor | Gemini | Accepted: RLS on it too |
| Pool exhaustion once sockets arrive | Gemini | Accepted: `pool_pre_ping`, request-scoped sessions; p13 note that socket auth uses a short session |
| Fail fast on empty `JWT_SECRET`; `DEMO_MODE` off by default | Gemini | Accepted |
| Kotlin generator must handle OpenAPI 3.1 `anyOf [T, null]` | Gemini | Accepted |
| Admin `/sales` 404 vs 403 | Gemini | Kept 404: bill lines don't exist for the admin role (ARCHITECTURE §8.1); asserted in tests |

## Flagged for prompt 13 (not p12's call)
Both reviewers noticed that `playbook/prompts/13_realtime_layer.md` disagrees with `docs/ARCHITECTURE.md` §5:
- **Socket shape:** the prompt has `/ws/route/{id}` and `/ws/shop/{id}`; the architecture has one `/v1/ws` with first-message auth and channel subscribe.
- **Event names:** they differ between the two.
- **Idempotency retention:** the prompt says 48 h; DATA_MODEL says 7 days.

p12 keeps `event.type` free text and the retention column-driven, so either choice works. The recommendation is to keep the architecture's single socket.
