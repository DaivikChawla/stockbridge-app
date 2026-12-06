# Codex review: p20b-pr-recheck (2026-12-06 11:43)

**Question:** Re-check: the piped diff answers your review in docs/reviews/2026-12-06-p20b-pr-codex.md (items 1,2,3,5,6 fixed; 4 recorded as a matching limitation, not consent). Are 1,2,3,5,6 actually closed? Any new bug introduced? Be brief, file:line.

**Hold merge.** Items **1 and 5** are closed for the reported races. **2 and 3** are partially fixed. **6** passes the original example but has a new regression.

- **P0 · #2, mic startup still loses the checked session.** The post-GET check catches a switch during the request, but the service then reads preferences and picks the current shop again. The watcher is asynchronous and compares only shop IDs. Carry the checked session and shop into engine startup and revalidate immediately before capture. `CounterRepository.kt:264` · `CounterService.kt:74,140,174`
- **P1 · New, an old payment prompt can reappear after a session switch.** If consent verification returns `NoAnswer` after another owner signs in, `askAgain(u)` can show the previous owner’s amount. Recheck the ticket before restoring the prompt and discard queued prompts when the session changes. `CounterRepository.kt:416,423,430`
- **P1 · #3, alert ownership is fixed, but the deadline still overruns.** A retry can start at the 30-second deadline and retain the unread alert for another five seconds. Bound the request by the remaining time and drop immediately on a session change. `CounterRepository.kt:220,229,277`
- **P2 · #6, a trailing comma can turn a balance into a payment.** The bracketed fixture is fixed, but `Payment received, ₹1,240, available balance` now keeps ₹1,240 as the credit amount. Reject that punctuation pattern and add a fixture. `UpiParser.kt:82,127`

**#1** uses the GET’s own answer and fails closed when a local change overtakes it (`ConsentRepository.kt:119`). **#5** rechecks the session, payment and known notification withdrawal after the suspending mic check (`CounterRepository.kt:569`). **#4** remains the recorded matching limitation.

Static review only. Gradle and device tests were not run. The read-only workspace prevented the progress-log update.
