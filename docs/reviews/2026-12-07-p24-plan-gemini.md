# Gemini review: p24-plan (2026-12-07 13:54)

**Question:** Do not run any commands or read files; answer only from the plan text given on stdin. Review this plan: find correctness risks, product-rule violations (owner approval before route changes, explicit consent before audio or notification reading, minimal data between shops), and anything in steps 2 to 4 that is wrong or underspecified. Ranked list, P0/P1/P2, at most 10 points.

*(Note: Per your instructions, no files were read and no commands were run, so citations below reference sections of the provided plan and `AGENTS.md` rather than repo `file:line` locations.)*

### P0 — Correctness & Product-Rule Risks

1. **`source: "typed"` consent exemption can bypass audio-capture consent (Step 4, "Typed demo vs spoken text"; `AGENTS.md` §5)**
   - **Risk:** If the backend exempts any request carrying `source: "typed"` without verifying server-side that demo/simulation mode is actually enabled for that environment/shop, a client can send `source: "typed"` to bypass capture consent for spoken text.
   - **Change:** Enforce the exemption on the server only when demo mode is enabled in server/shop configuration (never solely from a client-supplied field), and ensure the UI displays the required `"Simulated"` tag (`AGENTS.md` §5).

2. **`boundTo(session)` can run consent/audio/manual-save under a stale or signed-out shop session (Step 3, Android; `AGENTS.md` §5)**
   - **Risk:** Binding `ConsentRepository.confirmLive`, Manual parse/save, and the Sarvam socket URL to `ticket.session` means that if the owner signs out or switches shops while a ticket or capture is in flight, the request still attaches the *old* session's bearer token and `baseUrl`. That risks confirming consent or uploading sales/audio under the previous shop's account. Also, moving the session check into `MicAudioSource` right before `startRecording()` does not stop an already-open mic immediately on sign-out (Step 5 relies on a 30 s re-check).
   - **Change:** Assert `ticket.login == currentSession.loginId` right before executing `boundTo(session)` requests and inside `MicAudioSource.startRecording()`, aborting if the active session changed; stop `MicAudioSource` and `CounterService` immediately on sign-out rather than waiting for the 30 s re-check.

3. **`/sales` replay by `notification_hash` skips `begin_idempotent` without specifying concurrency locking (Step 4, "#/sales replay by `notification_hash`")**
   - **Risk:** Skipping the early `begin_idempotent` lookup to decide replay "under the lock with the consent guard" leaves two gaps: (a) in Postgres, `SELECT ... FOR UPDATE` on a non-existent `notification_hash` row does not block concurrent requests, so two simultaneous requests with the same `notification_hash` can both pass and double-record a sale; (b) if `Idempotency-Key` is also sent, skipping `begin_idempotent` can break normal idempotency-key semantics (e.g., same key with a different hash).
   - **Change:** Back `notification_hash` deduplication with a unique constraint on `(shop_id, notification_hash)` (or an advisory/idempotency lock acquired before the consent guard), and specify how `Idempotency-Key` and `notification_hash` interact when both are present.

---

### P1 — Contract, Migration & Underspecified Behavior (Steps 2–4)

4. **`reschedule` payload schema, binary-only backend validation, and minimal-data guarantee are underspecified (Step 2; `AGENTS.md` §4, §5)**
   - **Risk:** The Android card needs "the old and new van day" and binary-only answers (`accepted_qty = qty` or `0`), but the plan omits the backend `Offer`/projection fields for `old_van_on`/`new_van_on` and does not state that the backend rejects partial `accepted_qty` (`0 < accepted_qty < qty`) for `kind == "reschedule"`. Testing only that "the words are the same for both" also does not prove the `reschedule` JSON payload omits `giver_shop_id`/`giver_shop_name` for the receiver.
   - **Change:** Define the exact `reschedule` payload fields, enforce `accepted_qty in (0, qty)` on the backend for `reschedule`, and assert in backend tests that the receiver's API/event payload contains no giver shop id or name.

5. **`GET /shops/{id}/reorders/sent?van_on=` (or by id) is undecided and Retry-via-Send UX is unsafe (Step 4, "Sent-order lookup by id and van day")**
   - **Risk:** The endpoint contract is undecided (`?van_on=` "or by id"), `van_on` alone is ambiguous if a shop has multiple sent reorders on the same van day, and keeping **Send** enabled when the receipt fetch fails after `already_sent` risks confusing the owner or triggering a new submission with a fresh idempotency key.
   - **Change:** Return the existing `reorder_id` in the `already_sent` response, fetch by `GET /shops/{id}/reorders/{reorder_id}`, and disable **Send** while showing a dedicated "Retry loading receipt" action on fetch failure.

6. **Migration `0010` (`khata_entry.client_id`) vs shared Supabase deploy compatibility (Step 4, "Khata durable mutation id")**
   - **Risk:** The plan notes migration `0010` is "Not applied to shared Supabase." If backend code reading/writing `khata_entry.client_id` is deployed to shared Supabase before `0010` runs, all khata writes/replays will fail with missing-column errors. It also omits whether `client_id` is `nullable=True` for existing rows and how a replay with the same `client_id` but a different body is handled.
   - **Change:** Make `client_id` nullable for existing rows (Postgres `UNIQUE (shop_id, client_id)` allows multiple `NULL`s), validate payload match on replay, and mark migration `0010` as a required pre-deploy step for shared Supabase.

7. **API changes in Steps 2–4 omit `openapi.json` and client model regeneration (`AGENTS.md` §4)**
   - **Risk:** Step 2 (`reschedule` fields), Step 3 (`SessionOut.session_id`), and Step 4 (`GET /shops/{id}/reorders/sent`, `source: "typed"`) all change the FastAPI contract, yet none of the steps include regenerating `backend/openapi.json`, `web/src/lib/api/`, and Android `core/model` (Gates only runs `contract --check`).
   - **Change:** Add `openapi.json` and generated client regeneration to each backend step that alters schemas or endpoints.

8. **Sign-out notification clear may miss pre-upgrade or differently tagged notifications (Step 3, Push)**
   - **Risk:** Clearing only notifications tagged with the current `loginId` on sign-out can leave stale shop notifications visible if they were posted before the upgrade (without `loginId` in the tag) or under a fallback SHA-256 `loginId`.
   - **Change:** Call `cancelAll()` on sign-out (or explicitly clear both `loginId`-tagged and legacy/untagged notifications) before completing sign-out.

---

### P2 — Minor Underspecifications (Step 4)

9. **Wrong-code idempotent replay assumes 4xx persistence and per-attempt keys (Step 4, "Wrong code retried with the same key")**
   - **Risk:** Idempotency layers often persist only 2xx responses, and reusing the same key across *different* code entries would trap the user in the first wrong-code replay.
   - **Change:** Confirm the idempotency store persists 4xx wrong-code responses and that the client mints a new idempotency key per distinct code submission (reusing the key only on network retry of the same code).

10. **"Merged counts keep the submission id (#73)" is underspecified (Step 4)**
    - **Risk:** No endpoint, table, or merge rule is given for which `submission_id` wins when counts merge, nor how it interacts with Step 5's `expected revision` check for two phones counting one stop.
    - **Change:** Specify the target model/endpoint, deterministic `submission_id` retention rule, and test coverage alongside the expected-revision check.
