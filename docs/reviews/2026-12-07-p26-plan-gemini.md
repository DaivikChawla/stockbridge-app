# Gemini review: p26-plan (2026-12-07 11:57)

**Question:** Do not run any tools or commands; answer only from the text on stdin. It is a plan for a delivery-confirm feature in a FastAPI + Android app (owners must approve every stock/route change; driver sees no prices). Find correctness risks (stock accounting, races, idempotency, re-plan interplay), product-rule breaches and missing states. Rank P0/P1/P2, short.

*(No tools or files were accessed per your constraint; references below cite the plan sections and `AGENTS.md` on stdin rather than disk `file:line`.)*

### P0 — Correctness & Product-Rule Blockers

1. **Driver receives the owner confirmation code (`Backend §1` vs `§3`, `AGENTS.md §5`)**
   - `POST /v1/stops/{stop_id}/count` (called by the driver) returns the **4-digit owner code**, and `POST /v1/stops/{stop_id}/owner-answer` lets the driver confirm with that code. That lets a driver self-confirm any delivery without the owner, breaching the `AGENTS.md §5` rule that the owner must approve every stock/route change.
   - **Change:** Remove the 4-digit code from the `/count` response completely. Expose it only on `GET /v1/shops/{shop_id}/deliveries` (and/or the shop owner's push payload).

2. **Double-apply race on `owner-answer` (`Backend §3`)**
   - Both the shop owner (tap) and the driver (4-digit code) can call `POST /v1/stops/{stop_id}/owner-answer` with different `Idempotency-Key`s. The plan does not specify `SELECT ... FOR UPDATE` on the `stop` / `move` / `lot` rows or checking `stop.status == awaiting_owner`. Concurrent calls would double-decrement the giver lot and double-increment the receiver lot.
   - **Change:** Lock the `stop` row (`FOR UPDATE`), require `stop.status == awaiting_owner` (else `409 stop_closed`), and lock involved `move` and `lot` rows in a deterministic ID order before mutating stock.

3. **Drop leg before pick-up & `discrepancy` on rebuild (`Backend §1, §3, §4`)**
   - At a drop stop, `expected` is `move.picked_qty`. Nothing blocks a driver from calling `/count` on a drop stop while the move is still `approved` (`picked_qty` unset/0).
   - In `Backend §4`, `rebuild_route_plans` sets "both done once `delivered`", omitting `discrepancy`. A subsequent rebuild after a short drop would re-open a `discrepancy` drop leg as `pending`.
   - **Change:** Reject `/count` on a drop stop unless the move is `picked_up` (`409` or `422`). Treat `discrepancy` as drop-leg `done` in `rebuild_route_plans`.

4. **Driver trapped in `awaiting_owner` if "Count is different" (`Android Delivery §1` vs `Backend §1`)**
   - The UI offers "Count is different (back to the stepper with a note)" from the `awaiting_owner` state, but `/count` returns `409 stop_closed` unless `stop.status == pending`. The driver cannot correct a submitted count unless the owner taps "Not right" (which triggers `fail_stop` and moves the stop to `retry`).
   - **Change:** Either remove "Count is different" once `/count` is submitted, or allow the driver to supersede an `awaiting_owner` submission with a new `/count` (marking prior `delivery` rows `superseded` and invalidating the previous 4-digit code) before `owner-answer` commits.

5. **Zero-picked (`counted == 0`) reservation & paper side effects (`Backend §1, §3`)**
   - When `counted == 0` at pick-up, `cancel_move` voids drafts, and `/count` marks `handed_over_document_ids` with `handed_over_at`.
   - **Change:** Ensure `cancel_move` releases the full `approved_qty` reservation on the giver lot, skips/clears `handed_over_at` on voided drafts, and transitions the stop to `done` only when all moves on the stop are resolved.

---

### P1 — Races, Security & State Gaps

6. **In-process OTP rate limiter (`Backend §3`)**
   - "5 wrong tries lock it (in-process limiter like OTP)" resets on worker restart, does not share state across workers, and risks locking out the authenticated shop owner's tap if keyed only by `stop_id`.
   - **Change:** Persist `failed_code_attempts` (or `code_locked_until`) on the `stop` row in Postgres, and apply the lockout only to driver-submitted `code` attempts, never to the shop owner's tap.

7. **Outbox replay after `plan_version` bump or sign-out (`Android Delivery §1, §7`)**
   - An offline `/count` queued in the outbox with `plan_version = V1` will permanently fail with `409 plan_changed` if a re-plan bumps the route to `V2` before reconnect. Also, `delivery` outbox items aren't scoped by the task-25 login generation number.
   - **Change:** Define explicit outbox handling for terminal `409`/`422` responses (drop/park item and surface a prompt to the driver rather than retrying indefinitely) and clear or scope outbox entries on sign-out.

8. **Idempotency key on `422 wrong_code` (`Backend §3`)**
   - If the driver enters a wrong 4-digit code and the client reuses the `Idempotency-Key` (or the backend caches 422 responses), subsequent attempts will replay `422` or hit a key conflict.
   - **Change:** Do not store idempotency records for `422 wrong_code` (or generate a fresh `Idempotency-Key` per driver submission attempt).

9. **Driver `fail_stop(owner_refused)` while `awaiting_owner` & paper validation (`Backend §1, §3`)**
   - If a driver triggers `/fail` with `owner_refused` while the stop is `awaiting_owner`, existing `submitted` `delivery` rows would remain `submitted` instead of `disputed`/`superseded`.
   - On `/count`, `handed_over_document_ids` must be validated to belong to the stop's moves/shop (rejecting foreign IDs with `422`/`404`), and the driver's delivery-plan payload must only include `id`, `type`, `number` (no prices/amounts/PDF URLs, per ADR-034).

---

### P2 — Minor Gaps & Polish

10. **Stop screen transition when owner confirms while driver is offline (`Android Delivery §1, §2`)**
    - If the owner confirms on their phone while the driver is offline, reconnecting delivers `stop.confirmed` / `route.updated`. Ensure the open Stop Screen transitions from `awaiting_owner` to `done` (playing the `PaperMotion` stamp) rather than staying stuck on the code-entry state.
11. **Migration `0009` downgrade & `deliveries` query filtering (`Backend §2, Gates`)**
    - The `up/down/up` migration test will fail if `down` tries to restore the old `stop.fail_reason` check constraint while rows contain `owner_refused`; handle or document clean state on downgrade.
    - Ensure `GET /v1/shops/{shop_id}/deliveries` filters to `awaiting_owner` stops / `submitted` deliveries so confirmed or disputed stops don't linger in the owner's pending list.
