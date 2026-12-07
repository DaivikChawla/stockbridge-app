# Gemini review: p24b-plan (2026-12-07 15:43)

**Question:** Answer from the text below only; do not run any tools or commands. List P0/P1 issues for consent, money and minimal-data rules in this plan, briefly.

### P0 Issues

1. **P0 — Money & Idempotency: `/khata/heard` lacks an idempotency key and human-confirmation proof (Plan §1.4, `KhataHeardSave`)**
   - **Problem:** Khata entries are money records (`amount_paise`), and `AGENTS.md` §5 requires human approval before any money step. In the proposed two-step flow (`409 read_back_required` returning `{customer_label, amount_paise}` in `detail`, followed by a retry with `read_back`), any client can echo the `409` payload back without actual owner confirmation. Worse, `KhataHeardSave(text, noted_at, read_back)` has no idempotency key, so a network retry on the second call can create duplicate khata entries.
   - **Change:** Add an `idempotency_key` to `KhataHeardSave` (routed through `route_write` like `/sales`), and record an explicit owner-confirmation flag/timestamp (or keep `POST /khata` as the only write path after `/khata/parse` + UI confirmation, rather than overloading `/khata/heard` to write).

2. **P0 — Minimal Data & Money: Held tickets / payments visible or confirmable across login switches (Plan §1.5, `CounterRepository:574, 613, 671, 941`)**
   - **Problem:** Binding `CounterApi.payment` and `outbox.enqueueFor(thatSession, ...)` to `thatSession` fixes the outbound auth header, but the plan does not specify what happens to *in-memory/held* tickets or queued outbox items when the active shop login changes or logs out. If a held payment/bill from Shop A remains visible or confirmable while Shop B is logged in, Shop B's owner/helper sees Shop A's transaction (minimal-data breach) or confirms a money step for the wrong shop.
   - **Change:** Filter/clear active held-ticket UI state by `currentSessionId` on login change, and ensure outbox drain for `thatSession` never surfaces results/errors into a different active shop's UI (and aborts or parks if `thatSession`'s token is revoked/logged out).

---

### P1 Issues

3. **P1 — Consent: `/khata/heard` has no mic consent check (Plan §1.4, `/khata/heard`)**
   - **Problem:** `/khata/heard` processes captured speech (`heard`), yet unlike `/sales` (§1.1), the plan specifies no `consent_now` / mic-consent gate before parsing or writing.
   - **Change:** Require active mic consent on `/khata/heard` under `route_write` (same pattern as §1.1), and add a test for withdrawn mic consent → `403`.

4. **P1 — Consent: `GuardedStart` only checks consent on start/restart, not mid-session withdrawal (Plan §1.6, `GuardedStart`, `DeviceRestartGuardTest`)**
   - **Problem:** `AGENTS.md` §5 requires explicit consent before capturing audio. Checking login ID, gate, and consent only on `start`/`restart` leaves an already-running foreground mic recognizer active if the owner revokes mic consent or switches/logs out mid-session.
   - **Change:** Verify (and add if missing) an active observer on consent and session state that immediately stops the foreground mic service / `SpeechRecognizer` on consent withdrawal or logout/account switch.

5. **P1 — Consent: `synthetic()` fixture bypass not explicitly gated to Simulated/demo mode (Plan §1.2, `app/seed/demo_data.py`, `DEMO_TYPED_WORDS`)**
   - **Problem:** Skipping mic consent whenever `typed` is true and the text matches `DEMO_TYPED_WORDS` would allow a non-demo / live-mode request with those exact phrases to bypass mic consent if `synthetic()` does not also enforce demo/simulated mode and tag the resulting bill `Simulated`.
   - **Change:** Enforce in `synthetic()` that the mic-consent bypass only applies when the request/shop is in Simulated demo mode and the bill is tagged `Simulated`; otherwise require mic consent. Also note for correctness in §1.4: if `/khata/heard` re-parses `text` via LLM on the second request, non-deterministic `customer_label` casing/whitespace can cause spurious `409` loops unless normalised before comparison.

6. **P1 — Minimal Data: `RequestOut.lot_id` masking in `requests_out(..., viewer=p)` only covers one projection and breaks taker-side round-trips (Plan §1.3, `RequestOut.lot_id`)**
   - **Problem:**
     1. Replacing `lot_id` only in `requests_out(..., viewer=p)` leaves any other endpoint, delivery/route payload, or WebSocket event that serialises `lot_id` exposed unless audited.
     2. `uuid5(request.id)` is missing a UUID namespace argument (`uuid.uuid5(namespace, str(request.id))`), and if the taker app sends `RequestOut.lot_id` back in any approval/action payload, the stand-in UUID will fail server-side lot lookup.
   - **Change:** Audit all shop-facing projections/WS events for `lot_id` (and giver sales/stock fields), use a fixed namespace for `uuid5(NAMESPACE, str(request.id))`, check `lot.shop_id != viewer.shop_id`, and verify no taker-role request/approval endpoint expects `RequestOut.lot_id` back.

7. **P1 — Minimal Data: Deferred FCM registration retry not bound to originating login (Plan §2, "Device (FCM) registration retried when the network comes back")**
   - **Problem:** If FCM registration is queued offline and retried after a shop login switch (similar to §1.5), Shop A's device token can be registered under Shop B's session, routing Shop A/B push notifications (approvals, route updates) to the wrong shop.
   - **Change:** Bind the queued FCM registration retry to the originating `session` (or cancel queued registrations on logout/login switch and re-register for the active session only).
