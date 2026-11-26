# Gemini review: p12-plan (2026-11-27)

**Question:** Security and data-model review: tenancy leaks, missing indexes, migration risks, anything that blocks real-time in prompt 13.

Here is a security, data-model, and Prompt 13 readiness review of the Prompt 12 plan, ranked by severity.

---

### Critical

1. **Duplicate phone numbers across tenants break login and create a cross-tenant auth ambiguity**
   - **In the plan:** `app_user` has `UNIQUE (distributor_id, phone)` plus a non-unique index on `(phone)` for login, and `test_tenancy.py` tests "a second distributor with the same slugs and phone numbers."
   - **Why it blocks / leaks:** `POST /v1/auth/otp/request` and `POST /v1/auth/otp/verify` in [openapi.draft.yaml](file:///Users/parvdua/code/stockbridge-app/.claude/worktrees/p12-backend-core-cec218/backend/openapi.draft.yaml#L57-L97) authenticate by phone + OTP without a `distributor_id`. If two distributors share a phone number, `SELECT ... FROM app_user WHERE phone = :phone` returns multiple rows—either crashing (`MultipleResultsFound`) or logging the caller into the wrong distributor.
   - **What to change:** Either enforce `UNIQUE (phone)` globally on `app_user` (and use distinct phone numbers in `test_tenancy.py`), or add an optional `distributor_id` to `OtpRequest`/`OtpVerify` (returning `409` / requiring disambiguation when a phone exists in multiple tenants). Globally unique `phone` is simpler and safer for OTP login.

2. **`user_scope` uniqueness allows duplicate rows because of SQL `NULL` semantics, and needs composite tenant FKs**
   - **In the plan:** `user_scope unique (user_id, shop_id, route_id)`.
   - **Why it's a bug / leak:** In Postgres, standard `UNIQUE (user_id, shop_id, route_id)` treats `NULL != NULL`, so `(user_id, shop_id, NULL)` can be inserted multiple times. Also, without `distributor_id` and composite FKs on `user_scope`, a bug in `POST /users` or `PATCH /users/{id}` could assign a user from Distributor A to a shop or route in Distributor B.
   - **What to change:**
     - Add `distributor_id` to `user_scope` with composite FKs `(distributor_id, user_id) -> app_user(distributor_id, id)`, `(distributor_id, shop_id) -> shop(distributor_id, id)`, and `(distributor_id, route_id) -> route(distributor_id, id)`.
     - Add `CHECK (num_nonnulls(shop_id, route_id) = 1)`.
     - Replace the 3-column unique constraint with `UNIQUE NULLS NOT DISTINCT (user_id, shop_id, route_id)` (Postgres 15+) or two partial unique indexes: `(user_id, shop_id) WHERE shop_id IS NOT NULL` and `(user_id, route_id) WHERE route_id IS NOT NULL`.

---

### High

3. **Tally CSV import upserting distributor-level `batch` lets one shop mutate another shop's expiry date**
   - **In the plan:** `POST /shops/{id}/imports/tally` "Upserts `batch` by `(distributor, item, batch_code)` and creates `lot(source=opening)` at the shop."
   - **Why it's a data-integrity / cross-shop issue:** `batch` is shared across all shops under a distributor. If a helper at Shop A uploads a CSV with an existing `batch_code` (e.g. `B2307`) and a wrong/different `expiry_on`, an upsert (`ON CONFLICT DO UPDATE`) silently overwrites `expiry_on` for Shop B's lots too.
   - **What to change:** Look up `(distributor_id, item_id, batch_code)` first; if it exists with a different `expiry_on`, reject that CSV row as a row error (or `409`/`422`) rather than overwriting `expiry_on`. Only insert if missing (`ON CONFLICT DO NOTHING`).

4. **Prompt 13 real-time contract mismatch (`event.type` CHECK constraint & WS endpoints)**
   - **In the plan:** Enums are `text` + `CHECK` constraints, and `event` is created in `0001_core`.
   - **Why it risks blocking Prompt 13:** [docs/ARCHITECTURE.md](file:///Users/parvdua/code/stockbridge-app/.claude/worktrees/p12-backend-core-cec218/docs/ARCHITECTURE.md#L131-L162) defines `GET /v1/ws` with 12 event types (`twin.changed`, `agent.cycle_updated`, `route_plan.updated`, etc.), whereas [13_realtime_layer.md](file:///Users/parvdua/code/stockbridge-app/.claude/worktrees/p12-backend-core-cec218/playbook/prompts/13_realtime_layer.md#L15-L18) lists different names (`stock.changed`, `twin.updated`, `agent.step`, `consent.changed`, etc.) and `/ws/route/{route_id}`. If `0001_core` puts a strict `CHECK` constraint on `event.type` using only one list, Prompt 13 will hit DB constraint failures or require a migration.
   - **What to change:** Do not put a restrictive `CHECK` constraint on `event.type` in `0001_core` (validate event types in Python), and ensure `event` includes `distributor_id` with a composite FK `(distributor_id, route_id) -> route(distributor_id, id)` so tenant isolation holds on the outbox table too.

5. **Module-level `asyncio.Lock` and `route_write(route_id)` edge cases will break tests and Prompt 13 fan-out**
   - **In the plan:** `route_write(route_id)` takes a per-route `asyncio.Lock`, runs `SELECT ... FOR UPDATE` on `route`, bumps `version`, and commits. Used for stock count, import, and `demo/reset`.
   - **Three concrete risks:**
     1. **Event loop binding in tests:** A module-level `dict[UUID, asyncio.Lock]` binds locks to the first event loop and raises `RuntimeError: ... bound to a different event loop` across `pytest-asyncio` tests. Store the lock map on `app.state` (created in FastAPI `lifespan`).
     2. **Shop-to-route race:** `stock-counts` and `imports/tally` take `shop_id`, not `route_id`. If `route_id` is read before acquiring the lock, `route_write(route_id)` must re-check `shop.route_id == route_id` *after* acquiring `SELECT ... FOR UPDATE` on `route`.
     3. **`demo/reset`:** If `demo/reset` deletes and re-inserts the `route` row, `SELECT ... FOR UPDATE` inside `route_write(route_id)` will fail or lose the lock target. Have `demo/reset` reset child rows and update the existing `route` row in place (or lock at distributor level). Also clarify that `route_write` bumps `route.event_seq` (for Prompt 13 events) and returns committed events *after* `commit()` so Prompt 13 can fan them out outside the transaction.

6. **Idempotency key replay across shops / endpoints**
   - **In the plan:** `idempotency_record unique (actor_user_id, endpoint, key)`.
   - **Why it's a risk:** If `endpoint` stores the route template (e.g. `POST /v1/shops/{id}/stock-counts`) instead of the concrete path, and `body_hash` only hashes the JSON body, a client re-using a key across two shops could get the wrong shop's cached response.
   - **What to change:** Store `distributor_id` on `idempotency_record`, and store the **concrete request path** (including `shop_id`) in `endpoint` (or include method + path in `body_hash`).

---

### Medium

7. **Missing indexes for Prompt 12/13 hot paths and un-uniqued active `consent`**
   - **In the plan:** `consent (shop_id, kind) WHERE revoked_at IS NULL` is listed as an index, not `UNIQUE`. Several Prompt 13/15 tables lack indexes in the plan.
   - **What to change:**
     - Make `consent (shop_id, kind) WHERE revoked_at IS NULL` a **`UNIQUE`** partial index so concurrent grants cannot create two live consents of the same kind.
     - Add indexes needed for Prompt 12/13 queries:
       - `stock_count (shop_id, observed_at DESC)` (for listing and checking stale counts)
       - `lot (shop_id, batch_id)` (for FEFO / delivery top-up / import lookup)
       - `request (shop_id, status)` and `request (proposal_id, lot_id)` (for `/shops/{id}/inbox` on WS reconnect)
       - `route_plan (route_id, run_on, version DESC)` (for `/routes/{id}/plan/today` on WS reconnect)
       - `stop (route_plan_id, seq)`, `delivery (stop_id)`, `delivery (move_id)`, `move (proposal_id)`, `move (lot_id)`
       - `audit_event (distributor_id, at DESC)`

8. **`lot.updated_at` vs `reserved_qty` for offline `stock_count` flagging**
   - **In the plan:** `POST /stock-counts` marks counts as `applied` vs `flagged` by `observed_at` ([docs/ARCHITECTURE.md](file:///Users/parvdua/code/stockbridge-app/.claude/worktrees/p12-backend-core-cec218/docs/ARCHITECTURE.md#L95): "`observed_at < lot's last change` -> `flagged`").
   - **Why it matters:** If `lot.updated_at` is auto-updated on *every* column change (including `reserved_qty` when an agent proposal is approved), a helper's offline stock count will be falsely flagged even though physical shelf `qty` never changed.
   - **What to change:** Add an explicit `stock_changed_at` (or only update `lot.updated_at` when `qty` changes, not `reserved_qty`).

9. **Connection pool exhaustion in Prompt 13 (pool size 5 + overflow 2)**
   - **In the plan:** Pool size `5`, overflow `2`.
   - **Why it matters:** Prompt 13 adds WebSockets and the agent worker loop. If a WebSocket handler holds an `AsyncSession` open while waiting on messages, 7 clients will exhaust the pool.
   - **What to change:** Explicitly enforce in `db.py` / auth helpers that WebSocket auth/subscribe opens a short-lived session, verifies `user_scope`, and closes it before entering the socket loop; enable `pool_pre_ping=True`.

10. **Minor role-matrix mismatches in the Endpoints table**
    - `POST /batches`: Listed as `admin, accountant read` — ensure `POST /batches` is restricted to `distributor_admin` only (`accountant` is read-only per [docs/ARCHITECTURE.md](file:///Users/parvdua/code/stockbridge-app/.claude/worktrees/p12-backend-core-cec218/docs/ARCHITECTURE.md#L227-L238)).
    - `GET /shops/{id}/consents`: For `distributor_admin`, project status fields only (`kind`, `granted_at`, `revoked_at`, `text_version`) per §8.1 ("Yes (status only)"); for `helper`, restrict to assigned shops.
    - `GET /sales`: Returning `404` vs `403` for `distributor_admin` (decision 8 says `403` for role-not-allowed on a visible resource; `404` is fine if intentional, just make `test_privacy.py` assert it explicitly).

11. **`alembic_version` table and Supabase Security Advisor**
    - **In the plan:** Migration `0001_core` enables RLS on every table, then checks Supabase Security Advisor.
    - **Risk:** Alembic creates `alembic_version` in `public` without RLS, which triggers a Security Advisor "RLS disabled in public" warning.
    - **What to change:** Enable RLS on `alembic_version` as well (or place `alembic_version` in a non-exposed schema / enable RLS in `env.py` or a migration step).

---

### Low

12. **OpenAPI 3.1 `anyOf` nullables in `scripts/gen_kotlin_models.py`**
    - FastAPI emits OpenAPI 3.1 schemas where optional fields use `anyOf: [{"type": ...}, {"type": "null"}]` rather than `nullable: true`. Ensure `gen_kotlin_models.py` handles `anyOf` nullables and `$ref`s cleanly.

13. **Startup guard for `JWT_SECRET` and `DEMO_MODE`**
    - Fail fast on app startup if `JWT_SECRET` is unset/empty, and ensure `DEMO_MODE` defaults to `false` in `config.py` so demo OTP and `/v1/demo/reset` can never be enabled accidentally in production.

---

### What's solid in the plan
- Composite `(distributor_id, id)` unique keys + composite FKs on tenant tables are the strongest possible DB-level guard against tenancy leaks.
- Reading `user_scope` on every request/subscribe instead of baking shop/route IDs into the JWT ensures instant revocation/reassignment.
- RLS enabled with no policies on Supabase `public` tables cleanly locks down PostgREST while keeping `postgres` direct/pooler access simple.
- Keeping `twin/twin.py` pure and testing `upgrade -> check -> downgrade -> upgrade` in `test_migrations.py` will catch Alembic/SQLModel drift early.
