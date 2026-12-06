# Gemini review: p21-plan (2026-12-06 12:08)

**Question:** Do not run any tools or commands and do not read files: everything you need is in the context below (the plan, then backend/app/api/counter.py, backend/app/capture_flow.py and MicGate.kt). Review this plan for task 21 (shop Manual mode, one-tap answer, cash sales, bills with 10-minute edit and audit). Find correctness risks (stock return on edit, checksum, concurrency, idempotency, privacy, the 20b consent gates), missing states, and scope too big for one PR. Answer the four open questions at the end. Rank by severity.

Here is my review of the task 21 plan against `AGENTS.md`, `backend/app/api/counter.py`, `backend/app/capture_flow.py`, and `MicGate.kt`.

---

## Findings (Ranked by Severity)

### Critical

**1. `POST /v1/sales` does not enforce `notification_access` consent on the server (`counter.py`, `create_manual_sale`)**
- **Risk:** `payment_notification` calls `await cf.require_consent(p.session, shop.id, "notification_access")`, but `create_manual_sale` does not. Under §2e, a late alert sends `notification_hash`, `paid_paise`, and `upi_app` directly to `POST /sales`, which creates a `PaymentEvent` if none exists. Without a server-side consent check, a client bug or replay can persist a notification-backed payment after consent was revoked.
- **Change:** In `create_manual_sale`, call `await cf.require_consent(p.session, shop.id, "notification_access")` whenever `body.notification_hash` is non-null.

**2. Late-alert `AlertTicket` must not enter the offline outbox (§2b, §2e)**
- **Risk:** §2b queues Manual bills to `OutboxKind.Sale` when offline, while §2e requires `still(ticket)` and `confirmNow(NOTIFICATION_ACCESS)` at Save time. If a bill carrying a held late alert (`notification_hash` / `upi_app`) is queued offline, `confirmNow` cannot run, and the outbox would later submit notification data after the ticket expired or consent was revoked.
- **Change:** Never persist `notification_hash` / `upi_app` from a late alert into the outbox. If the device is offline when saving a late-alert bill, block the notification path (or require explicit "Type amount" / Cash) and discard the `AlertTicket` on Clear or Back navigation.

**3. Stock return on bill edit lacks explicit `route_write`, `Lot` locking order, and `stock.changed` merge (§1b; `capture_flow.py` `_take_stock`, `write_bill`, `_sale_events`)**
- **Risk:**
  1. §1b says "lock the sale row; put the old lines' units back on their lots" without specifying `route_write`. Without `route_write`, concurrent sales or moves on the same shop can race on `Lot.qty` and `Route` event sequence numbers.
  2. Returning units to `sale_line.lot_id` must lock those `Lot` rows (`with_for_update(of=Lot)`) in deterministic order (`Lot.id`), increment `lot.version`, and update `stock_changed_at` / `updated_at`—just like `_take_stock` does.
  3. `write_bill` only includes `lot_ids` from `_take_stock` in `_sale_events`. If a `saved` bill is edited into a `flagged` (mismatch) bill, `_take_stock` is skipped, so `stock.changed` would never be emitted for the returned lots.
- **Change:** Run `POST /v1/sales/{sale_id}/edit` inside `route_write`, lock returned `Lot`s in `Lot.id` order, and merge `returned_lot_ids` with the newly taken `lot_ids` into a single `stock.changed` event. Also ensure `edit` does not double-increment `sale.version` when calling `write_bill(..., update=True)`.

---

### High

**4. 10-minute edit window vs `needs_answer` bills (§1b, §2a)**
- **Risk:** §1b measures the 10-minute window from `sale.created_at`. Because §2a supports "Answer later", an owner who answers a `needs_answer` bill 12 minutes after it was created gets an immediately uneditable `saved` bill.
- **Change:** Either start the 10-minute window from when the bill first entered `saved`/`cash_confirmed` (or `updated_at` on `answer_sale`), or document that `created_at` is intentional and compute `editable_until` from the exact same timestamp.

**5. `MicGate` lifecycle and Auto-to-Manual mic handoff (`MicGate.kt`; §2b)**
- **Risk:**
  1. `MicGate` is explicitly not thread-safe ("call it from one thread (the service's main thread)").
  2. In `MicGate.open()`, `phase` stays `Phase.Open` after `listen()` returns. For Auto's loop that's fine, but for Manual hold-to-talk, `SpeechRecognizer` can stop early on silence/error while the user is still holding the button, leaving `MicGate` in `Phase.Open`.
  3. Switching from Auto to Manual while Auto's service is tearing down its mic asynchronously can cause a race on `SpeechRecognizer` / `AudioRecord`.
- **Change:** Call `MicGate` strictly on `Dispatchers.Main`; reset `phase` (or invoke `close()`) in a `finally` block when `listen()` finishes; and serialize mic ownership so Manual's `MicGate.open()` waits for Auto's mic release to complete.

**6. Empty `items` on `SaleEditIn` or `ManualSaleIn` (`counter.py`, `capture_flow.py` `STATUS`)**
- **Risk:** In `capture_flow.py`, `checksum.reconcile([], None, ...)` returns `status="empty"`, which `STATUS["empty"]` maps to `"flagged"`. Sending `items: []` on a cash edit would turn a `cash_confirmed` bill into an empty `flagged` bill.
- **Change:** Reject `items == []` with `422` on both `ManualSaleIn` and `SaleEditIn`.

**7. Offline Cash + Khata outbox atomicity (§2c)**
- **Risk:** Queueing `OutboxKind.Sale` and `POST /shops/{id}/khata` as two independent outbox items means the khata entry could fail or execute out of order if the sale fails or is retried.
- **Change:** Drain the outbox strictly FIFO per shop and link the khata outbox entry to the sale's `idempotency_key` (or `sale_id`) so khata is skipped if the sale permanently fails.

---

### Medium

**8. `SaleOut.upi_app` is `None` when amount is typed manually (§1c, §2d; `counter.py` `create_manual_sale`)**
- **Risk:** `create_manual_sale` only creates a `PaymentEvent` when `payment_id` or `notification_hash` is present (and defaults `upi_app` to `"phonepe"` there). A Manual UPI bill with a typed amount has no `PaymentEvent`, so `SaleOut.upi_app` is `None`.
- **Change:** In Bills detail (§2d), handle `upi_app == null` gracefully (e.g. `"Paid by UPI · 10:42"`), and consider not defaulting `upi_app` to `"phonepe"` in `create_manual_sale` when unknown.

**9. Missing UI/offline states (§2a, §2b, §2d)**
- **Top-items offline/empty cache:** Cache `top-items` and the active catalogue in Room so Manual's 3-tap flow works immediately offline.
- **Hold-to-talk error states:** Handle mic permission denied, `SpeechRecognizer` unavailable/no-match, and `micStart` blocked/403.
- **`GET /v1/sales?since=` timezone boundary:** Specify that `since` filters on server `created_at` (or `client_created_at`) consistently with IST day grouping in Bills so offline bills near midnight don't vanish from "Today".
- **Undo timer on navigation (§2a):** Flush `sendChosenNow` (or cancel cleanly) if the user switches tabs or presses Back during the 5 s Undo countdown.
- **Bills detail `needs_answer`:** Hide "Change bill" while `status == "needs_answer"` (since §1b returns `409 not_editable`).

**10. Scope is too large for one PR**
- **Risk:** Combining a DB migration + 4 backend changes + contract regen + `OneTap` refactor + `ManualScreen` + `MicGate` + `CashConfirm`/Khata + 20b late-alert fix + a brand-new `feature:bills` Gradle module + Smart Suggestion + translations + emulator screenshots in one PR makes review and bisecting regressions hard.
- **Change:** Split into 3 PRs (stacked if needed):
  1. **Backend + Contract:** migration `0006`, `top-items`, `sales/{id}/edit`, `sales?since=`, `SaleOut` fields, `test_bills.py`, `gen-api-clients.sh`.
  2. **Counter (`OneTap`, `ManualScreen`, `CashConfirm`, 20b late-alert fix).**
  3. **`feature:bills` module + Smart Suggestion.**

---

## Answers to Open Questions

1. **Spoken words + tapped tiles (`POST /v1/counter/{shop}/parse` vs `text`-only):**
   - **Go with (a): read-only `POST /v1/counter/{shop}/parse` (no DB write, no pool).** The owner sees and can adjust parsed lines before Save, can combine voice and tile taps in one bill, and `POST /sales` always receives structured `items` (no LLM latency on Save, works with offline Save once parsed). Gate it with `counter_shop`, never store `text`, and disable/fallback cleanly when offline.
2. **Edit window for cash bills:**
   - **Agree with 10 minutes for both `saved` and `cash_confirmed`, and any time for `flagged`.** Leaving cash bills editable indefinitely weakens the audit trail and stock/khata consistency.
3. **Smart-suggestion thresholds:**
   - **Reasonable.** Compute the "last 10 Auto bills" from the already-fetched week's bills (and don't suggest Auto if fewer than 10 Auto bills exist) so it adds no extra network call.
4. **Anything in 2e that weakens the 20b gates?**
   - **Yes:** (1) `POST /sales` needs `cf.require_consent(p.session, shop.id, "notification_access")` when `notification_hash` is sent, and (2) late alerts must never be queued into the offline outbox (see Critical #1 and #2 above).
