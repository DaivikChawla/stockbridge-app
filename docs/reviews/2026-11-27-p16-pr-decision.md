# p16 PR: second-opinion decision

Reviewers: agy ✓ (`2026-11-27-p16-pr-gemini.md`, 8 points), a fresh read-only reviewer subagent ✓ (10 points),
Codex ✗ (usage limit until 26 Dec).

## Fixed
- **Accountant could read WhatsApp text in `GET /v1/audit-events`** (subagent; the text quotes a shop's selling
  rate). The accountant's view now drops `detail.text`; tested.
- **One bad request row could roll back the whole reminder sweep** (subagent). Rendering and sending are
  guarded; a failure writes `message.whatsapp_failed` (key and error type only) and the sweep goes on; tested.
- **TTS lock leaked on error; the cache key hashed text longer than what was spoken** (both). `finally` pops
  the lock; text is cut to 500 characters before the key. Cache reads and writes moved off the event loop.
- **Admin questions were logged as the shop's** (agy). The trace says "The office (for …)"; the audit row
  has `asked_by_role`.
- **Closed offers were explained as if open** in the template fallback (agy). A closed request now gets its
  closed message.
- **`history` items had no length cap; a blank question passed** (both). Each item ≤ 300 chars; blank → 422.
- **The other-shop name check split Devanagari and Gurmukhi words at vowel signs** (both). It now splits on
  spaces and punctuation after NFC; tested with Hindi and Punjabi names.
- **The trace could grow without end from questions** (subagent). At most 50 `explain` lines per cycle; later
  questions go to the audit log only.
- **The rate limiter never forgot idle users** (subagent). Idle entries are dropped.
- **WhatsApp audit locale could differ from the rendered one** (agy). The rendered locale is stored.
- Tests added for the gaps the subagent named: 404 for accountant, driver, café helper and another shop on
  `/ask` and `/audio`; the 429 limiter; the audit redaction; the sweep with a bad row.

## Rejected, with reasons
- *Move the rules out of the Lyzr message into the Lyzr agent's config* (agy). Lyzr has one `message` field; the
  rules travel with each message so they can't drift from the NIM prompt. The prompt holds no other shop's
  data, so an injection can at most mislead about this one request, and the output checks still apply to
  whatever Lyzr returns. The README says to keep the studio agent's own instructions short.
- *Check every shop of the distributor, and short names* (agy). The model never sees any other shop's name,
  so the check is defense in depth; the route's shops are the ones an owner might know. Short tokens
  (< 4 chars) would reject ordinary words.
- *Allow-list only numeric fields for the number check* (agy). Pack sizes ("500g") and dates are legitimate in
  an answer; the remaining risk (a model inventing a number that happens to appear elsewhere in the grounding)
  is low and never moves money.
- *Order `Answer` rows* (subagent). `answer.request_id` is unique: there is at most one row.
- *Bound the TTS cache size* (subagent). Deferred: messages are short and few in the demo; noted in ADR-018
  (move to object storage with an age sweep before more than one instance).
- *Shared rate-limit storage* (subagent). One API process by ADR-010; noted in the code.
