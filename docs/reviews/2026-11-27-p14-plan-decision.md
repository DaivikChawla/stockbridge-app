# p14 plan: second-opinion decision

**Reviewers.** Codex: out of usage until 26 Dec (same as p13). `agy -p`: no output (a tool needed a permission headless mode can't grant). Both answer files were empty and are not kept. A fresh reviewer subagent answered the prompt's question instead: "What will break in a noisy kirana with two people talking? How should sessions and payments be matched more robustly?"

## Accepted (changes to the plan)
1. **Lines, not sessions, are what a payment consumes.** Each heard line keeps `heard_at` (server clock) and `consumed`. A payment takes the best-fitting set of unconsumed lines heard in [received − 120 s, received + 30 s]; the rest stay open for the next customer. The session is only a grouping (one open per shop, partial unique index).
2. **Optional lines in the checksum** (TV, a second customer, a repeat). The full set is tried first. If it only fits after leaving lines out, the bill is **never saved on its own**: it becomes `needs_answer` with one confirm question ("Parle-G ×3 + Surf ₹20 = ₹50? Lays ×1 left out"). Ties → flagged.
3. **Cancellations.** "nahi / rehne do / cancel / hata do" (and Devanagari/Gurmukhi forms) right after an item remove it. The LLM schema gets `op: add | remove`.
4. **Utterance ids.** Device text carries a client `utterance_id`; Sarvam finals get a server one. Re-sends don't double-append.
5. **Order and concurrency.** Every heard line and payment goes through `route_write` (route lock + row lock), so two payments take disjoint lines.
6. **Payment before transcript.** An unmatched payment waits 30 s; a later line re-runs the same matcher against it.
7. **Clock skew.** Matching uses server receive time for both lines and payments; the phone's `posted_at` is stored only.
8. **Duplicates and debits.** Notification hash (from the app, or server-made from app + amount + UPI ref/text) is unique per shop; a repeat returns the first result. Debits, requests, promos and refunds parse to "ignored".
9. **Latency.** Parsing happens when a line is heard, not when the payment arrives, so the payment path never waits for the LLM. LLM timeout 2 s, then rules.
10. **Cash in Auto mode.** `POST /v1/counter/{shop_id}/close {cash}` turns open lines into a cash bill the owner confirms.
11. **Privacy.** Runs of 4+ digits are scrubbed from `heard`; consent is re-checked on every final transcript, not only at connect.

## Rejected
- ASR-confidence gating: Sarvam's realtime transcript has no per-word confidence. The checksum with optional lines is our noise filter.
- Heuristic de-duplication of repeated items: optional lines cover it without guessing.
