# Plan decision: task 21 (Manual mode, one-tap, cash, bills)

Reviews of `2026-12-06-p21-plan.md`: Codex (`2026-12-06-p21-plan-codex.md`) and Gemini (`2026-12-06-p21-plan-gemini.md`; the first headless run tried a tool and was refused, the second was told to use only the context on stdin and answered). Under autopilot (ADR-022) this replaces the human plan approval.

## Both agreed, taken
1. **Server consent on `POST /sales` (P0).** The phone's checks are not enough for a bill that carries captured data. `create_manual_sale` now requires a live `notification_access` consent when the bill carries `payment_id` or `notification_hash` from a real UPI app, and a live `microphone` consent when it carries `text` (spoken words), unless it is the demo's `simulated_upi`. Checked before the idempotency replay and again inside the route lock. This also covers task 24's "backend `/sales` replay consent check"; the PR says so.
2. **A late alert never enters the outbox (P0).** A Manual bill with a late alert's hash is saved online only, under the alert's own ticket (`still(ticket)` and `confirmNow` right before the POST). Offline, the draft stays in memory and the screen says "Connect to save this UPI bill" (or the owner types the amount / takes cash, which drops the alert).
3. **Edit runs inside `route_write`; lots locked in id order; one `stock.changed` with the returned and the taken lots; `write_bill` bumps the version once (P1).**
4. **Read-only parse endpoint (open question 1, option a).** `POST /v1/counter/{shop_id}/parse {text}` → lines with candidates; microphone consent; no write, no pool, text never stored or logged. Spoken lines join the tile basket; a line with two packs is asked with the shared one-tap chips before it joins. Save always sends `items`.
5. **10 minutes for saved and cash bills; flagged bills fixable at any time (open question 2).**
6. **Empty item lists are refused** (`ManualSaleIn.items` and `SaleEditIn.items`: at least one).
7. **Split the work?** Both suggested three PRs. Not taken: autopilot runs one task per branch and PR, and the parent merges it as one unit. Instead the commits are layered (backend and contract, then counter, then bills) so the review can follow them, and smaller pieces were cut (below).

## One raised, judged
- **Edit window from the answer, not the creation (Gemini).** Taken: new `sale.settled_at`, set when a bill first becomes saved or cash-confirmed; the window is 10 minutes from it. An answer 12 minutes after the payment still leaves 10 minutes to fix it.
- **A saved bill must not be edited into a "doesn't add up" bill (follows from Codex's "a transition cannot extend its window").** Taken: an edit of a saved UPI bill must add up to the amount paid, else 422 `does_not_add_up` with both totals; the phone shows them. A flagged bill may stay flagged after an edit (a better reading), and becomes saved when it adds up.
- **Stock already counted after the sale (Codex).** Taken: if an applied stock count on one of the bill's lots happened after the bill was settled, the edit is refused (409 `stock_counted`), since giving units back could invent stock. Flagged bills never took stock, so they have nothing to give back.
- **Bind confirmation to what was shown (Codex).** Taken: cash needs `confirmed_total_paise` equal to the total the server works out (409 `total_changed` otherwise), on new cash bills from Manual and on cash edits. `SaleAnswer` gains an optional `version`; a stale one is 409. UPI edits always check against the original `paid_paise`.
- **Khata as one linked command (Codex).** Taken: `ManualSaleIn.khata_label` makes the cash bill and its `KhataEntry` (with `sale_id`) in one transaction. A bill on khata can't change its total by an edit (409 `on_khata`) until a balance adjustment exists (follow-up).
- **Edit history only inside the shop (Codex).** Taken: `edits` is filled on `GET /sales/{id}` and the edit response only; `audit_event` gets `sale.edited` with the sale id, version and statuses (no amounts, no lines, since admins and accountants read audit detail). `sale_edit` has RLS and no Supabase API grants.
- **Payment claimed by Auto while Manual is open (Codex).** Partly taken. A waiting payment is open to Auto matching for 30 s only (`LATE_WINDOW`); after "nothing heard" it can't be taken. Within that window, Manual's save with `payment_id` can get 409 `payment_used`; Manual then shows the bill that took it and keeps the draft. A server-side claim row is not added (follow-up if it shows up in drills). "Switch to Manual" on a mismatch no longer starts a second bill for the same payment: the mismatch's main action opens that bill's editor in Bills.
- **`late` and the alert time carried on `UnverifiedPayment` (Codex).** Taken.
- **MicGate phase after a one-shot listen ends; one mic owner (Gemini, Codex).** Taken: hold-to-talk closes its gate when the one-shot ends; it is enabled only while the Auto service is off or stopped. Release asks the recognizer to stop and waits (bounded) for the final result.
- **Catalogue beyond the 12 tiles (Codex).** Taken: "All items" sheet (search by name) for Manual and the bill editor.
- **Bills totals over `client_created_at` in IST; unresolved bills not in the confirmed total; the Simulated tag in Bills (Codex).** Taken.
- **Cache top items and catalogue in Room for offline start (Gemini).** Not taken now: online-first (AGENTS.md §4); the tiles stay in memory once loaded. Noted as a follow-up.
- **FIFO outbox for khata (Gemini).** Moot: khata travels in the same request as the cash bill.
- **Suggestion thresholds (open question 3).** Codex's simpler rule taken: Auto→Manual when at least 4 Auto bills today and at least half needed a tap or were flagged; Manual→Auto when mic consent is live and, of the shop's last 10 Auto bills (fetched with the week's bills), at least 8 saved with no tap. No Manual-count hurdle.

## Cut from this PR (follow-ups)
- Sarvam in Manual hold-to-talk (its socket writes into the Auto pool; needs a transcribe-only mode). Manual uses the on-device recognizer through `MicGate`.
- Room cache of tiles and catalogue.
- A server-side payment claim for Manual.
- Khata balance adjustment on an edit.

## Revised API (additive)
`GET /shops/{id}/top-items`, `POST /counter/{shop}/parse`, `POST /sales/{id}/edit`, `GET /sales?since=`; `SaleOut` + `version, created_at, settled_at, captured_by, upi_app, taps, editable, editable_until, edits`; `ManualSaleIn` + `confirmed_total_paise, khata_label`; `SaleAnswer` + `version`. Migration 0006: `sale.taps`, `sale.settled_at`, table `sale_edit`.
