# p36 PR decision

Reviewer: Codex on `git diff main...HEAD` (`2026-12-14-p36-pr-codex.md`). Gemini (`agy`) refused in headless mode
at plan time (a tool permission), so it was not asked again.

## Fixed
- **P1.1 A payment can stay without a bill** (A pays, nothing heard, B pays 40 s later, then the shop goes quiet).
  `close_expired` now also runs on every heard line, not only on the next payment. In Auto mode the counter hears
  someone soon after, so the last payment of a busy spell gets its flagged bill then. This no longer races the
  owner's Manual save, because Manual takes over an untouched flagged bill (A5). Test:
  `test_the_last_payment_gets_its_flagged_bill_when_the_counter_next_hears_someone`.
- **P1.3 Parse timing decides who is billed.** A line is stamped when it arrives. A payment saved while the words
  were being parsed comes after them, so the retry tries it first: words before a payment are its customer's.
  Test: `test_words_parsed_while_the_next_payment_came_in_are_that_payments`.
- **P1.4 "Surf, Rs 20 Good Day"**: the price was bound to Surf. A count or price said after an item is now that
  item's only if no other item follows it, looking past units and "of". **P2.5** ("Surf, teen packet Maggi",
  "Maggi, two packets of Lay's") is fixed by the same rule. Tests in `test_capture_parse.py`.
- **P2.6 "0 Maggi"** made a qty-0 line that the database refused, which lost the whole utterance. A number below 1
  is never a count.
- **P2.7** A "no" on a confirm question emitted `sale.saved`. The rewrite in `answer_sale` is removed:
  `_sale_events` sends `sale.saved` only when a bill is first settled. Test: `test_saying_no_emits_no_sale_saved`.

## Not changed, and why
- **P1.1's suggestion: a placeholder bill on every payment at once.** That would change `PaymentOut.status` from
  `waiting` to `flagged`. The Android counter keys its "say the items" and Manual hand-off on `waiting` (task 35
  owns Android), so this waits for a coordinated change. Gap left: a payment that is the very last event of the
  day (no later payment, nothing heard after it) stays `waiting` until the shop's next activity. The phone already
  shows it as "nothing heard, use Manual".
- **P1.2 Pay first, then another customer's words within 30 s that add up exactly.** This is the
  "payment before the words" flow from prompt 14: a match within 30 s saves on its own. Asking every time would
  add a tap to the demo's pay-first story. A match after 30 s now asks.
  Reclaim then "no": the lines stay on the rejected bill, which the owner fixes in Bills, and the earlier payment
  keeps its empty flagged bill. Both bills need the owner anyway.

## Round 2 (14 Dec): model switch, 4 s timeout, payments wait for a parse

Codex review of the later diff: `docs/reviews/2026-12-14-p36-pr-codex-2.md`. All six findings taken.

| Finding | Decision |
|---|---|
| P1 a waiting payment could take words the next customer began after it arrived | Fixed. The payment's time is its arrival; it waits only for parses that began before it, and its first check uses only lines heard by then (`payment_pool(upto=)`). Test with Codex's Surf / Lay's case; it fails without the cap. |
| P2 the 400 retry could outlast the payment's wait | Fixed. One deadline for both tries; the wait is the timeout plus 2 s, capped at 15 s. |
| P2 the model's count from "one second", "Rs 10", or a count another line freed | Fixed. Whole number spans, "one second" / "ek minute" and "de do" are not counts, other lines' counts are read before any change. Tests for each. |
| P3 a stale answer could settle a Manual replacement | Taken as low risk: takeover needs zero taps on the question, and the phone sends `version`. Left as is, noted for the Android follow-up. |
| P3 an unrelated 400 mentioning "thinking" was retried | Fixed: only a 400 naming `chat_template_kwargs` or `enable_thinking`. Test added. |
| P3 sleep-based concurrency tests | Fixed: barriers (the parse holds until the payment is seen waiting), plus failure and deadline cases. |
