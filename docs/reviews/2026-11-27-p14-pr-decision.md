# p14 PR review: decision

**Reviewers.** A fresh reviewer subagent read `git diff main...HEAD -- backend/`. Codex is out of usage until 26 Dec; `agy -p` gave no output on the plan, so it was not asked again.

All 11 findings held up and are fixed (tests in brackets):
1. **Cash close billed lines the owner never saw.** `POST /v1/counter/{id}/close` now takes the `line_ids` and `total_paise` shown; anything changed → 409. [`test_cash_in_auto_mode_needs_the_owner`]
2. **A single fit among truncated combinations was saved.** `reconcile` never returns `match` when the product of choices is over the limit; the subset search gives up the same way. [`test_too_many_pack_choices_is_never_a_match`]
3. **Manual bill vs. its payment.** `ManualSaleIn.payment_id` ties a `waiting` payment to the bill; the amounts must agree; the payment can't get a second Auto bill. [`test_manual_bill_for_a_waiting_payment_by_id`]
4. **The owner's "no" came back.** A rejected bill is marked and skipped by the late-words retry. [`test_saying_no_to_the_confirm_flags_and_releases_the_lines`]
5. **Audio kept flowing after a consent revoke.** The socket re-checks access and consent every 10 s while audio flows and closes 4403. [`test_revoking_consent_stops_the_audio`]
6. **A pooled connection held during the LLM call.** The read transaction commits before parsing.
7. **A database error looked like a Sarvam failure.** `on_final` reports `error server_error` and keeps the stream.
8. **Lines stuck on a flagged answer.** Any answer that ends flagged gives its lines back.
9. **Server-made notification hash.** Now app + amount + phone time + UPI reference; never the text (no payer fingerprint, two equal payments stay two).
10. **The counter GET took row locks.** `pool(lock=False)` for reads.
11. **Flagged bills sent item totals to the dashboard.** Only saved and cash-confirmed bills carry `item_qty` (the twin already counts only those statuses).
