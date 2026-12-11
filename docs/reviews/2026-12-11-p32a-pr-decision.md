# Task 32a: review of the PR diff (11 Dec)

**Reviewers.** Codex: out of quota until 12 Dec, 02:48. Gemini (`agy`): the first run was refused a
command in headless mode (that permission was left as it is); asked again from the piped diff only, it answered. A fresh
reviewer agent stood in for Codex, read-only, in a clean checkout without any `.env`. It found no
blocker. It ran the twin code and TanStack Query itself to check its claims.

## The reviewer agent
| # | Finding | Decision |
|---|---|---|
| 1 | Cancelling first reads on every burst could keep a page empty for ever under steady events on a slow uplink | **Taken** (a regression of this PR). The first read now finishes and is followed by one more; unit test added |
| 2 | A demo line takes every pooled word, also the next customer's if he already spoke | **Cue in DEMO_SCRIPT**, no code: with both baskets in the pool, ₹50 fits several ways, so matching lines to the amount would not separate them either. No stock or amount goes wrong |
| 3 | Two lots of one item in a shop: the later lot can look a few units too high until pick-up | **Listed**: older than this PR, not in the seed, and what-if shares the formula. The decision file now says so |
| 4 | Overview says "the agent hasn't run" while the run is loading or failed to load | **Taken** |
| 5 | Old data can sit under "Live" while one endpoint keeps failing | **Listed**: failed reads are tried every 15 s, and the server still checks consent. A "couldn't refresh" note is a follow-up |
| 6 | What-if with a very late van counts some claims as lost | **Listed**: the total that expires is the same, and the seed needs a delay of more than 16 days |
| 7 | Offers made just before midnight of a van day close within minutes | **Cue in DEMO_SCRIPT** |
| 8 | The error panel flips to a skeleton on every heal | **Listed**: cosmetic, and only with no data at all |
| 9 | The refusal card still used the old unit count | **Taken** |

## Gemini
| # | Finding | Decision |
|---|---|---|
| 1 | `invalidateQueries` does not restart a running refetch that has data | **Rejected**: the installed query-core sets `cancelRefetch: options.cancelRefetch ?? true` in `refetchQueries` |
| 2 | A demo line takes words it should not: from a late outbox bill, or the next customer's | **Taken** for a late bill (with a test); the next customer is the cue above |
| 3 | `isLoadingError` everywhere hides failed refreshes | **Partly taken**: the delivery view's drafts, moves and failures warn again on any failure, and the consent view never shows an old read. Elsewhere listed (row 5 above) |
| 4 | `answer_by` near midnight, and on real routes | Cue as in row 7. **Rejected** for real routes: the next van day is always after today, so the 12 hours apply only to a pinned day |
| 5 | Stock tab: a lot that leaves completely could read "cutting close", and units leaving early counted as ahead | **Taken** |
| 6 | A cached trace could show to the accountant after an admin signs out | **Rejected**: each sign-in gets a new query client, and the server sends that role no trace |
| 7 | The accountant test leaned on an earlier test; the CI readiness loop could pass on a dead server | **Taken** |

## Second review round (11 and 12 Dec): the coordinator's review of 9e8b4cd, then a fresh reviewer agent on the fix
Codex was still out of quota, so a fresh reviewer agent read `git diff 9e8b4cd..9488c70`. It stopped once at the usage
limit and was resumed. It reproduced most of its findings on a throwaway database.

| # | Finding | Decision |
|---|---|---|
| C1 (blocker) | An approved move that never leaves (a No or no answer about a new day, or no report) keeps its reservation for good, and the lot drops off the at-risk list | **Taken**: the worker's sweep cancels it once the van day is over (ADR-038), `test_never_left.py` |
| C2 | Delivery hides a failed re-read of the plan | **Taken**: `plan.isError` warns, Try again reads it (`p32.spec.ts`) |
| C3 | A model "no items" with rule lines is logged as a fallback | **Taken**: `parse_answered`, test in `test_capture_parse.py` |
| C4, C5 | Misplaced comment in the lots page; the Playwright config said e2e is not in CI | **Taken** |
| R1 (blocker) | A cycle that was open at the cancel reused the holder's refused yes for the freed units ("already agreed"), so moves were approved for a day the giver had refused | **Taken**: a move that was approved and then cancelled uses up the yes (`test_freed_while_a_run_is_open…`) |
| R2 | An unanswered count from the old day held a move on its new day for good | **Taken**: only a count from the move's own van day holds it (`test_a_count_from_the_old_day…`) |
| R3 | Stock freed while a cycle was open was never planned again | **Taken**: the open cycle plans a recovery run when it ends; a failed stop's protective cancel too (same test as R1) |
| R4 | On the real clock owners were asked again at midnight | **Taken**: a real route frees stock from 8 am to 9 pm IST (`test_the_real_clock_frees_stock_by_day_only`) |
| R5 | A No to a new day is not remembered, so a later run can offer the same lot to the same owners | **Listed** in ADR-038: it needs a new failed stop each time; a No stays a No |
| R6 | The copy promised a cancel for goods already in the van | **Taken**: those say "in the van; the office decides" |
| R7 | A simulated tick cancels moves on a route that is not pinned | **Rejected**: demo mode and admin only, and the same tick already expires questions; ADR-038 point 6 says so |
| R8 | "Cancelled" overrode a move that had been moved to another day | **Taken**: only for a move still on the day it was asked about |
| R9 | Tests missed the open-cycle, old-count and midnight paths; the budget check was loose | **Taken**: three tests added, the budget is exact where one move goes to the shop. Each new guard was broken on purpose and a test failed |
| R10 | The sweep's query runs every 2 s with no index of its own | **Listed**: fine at demo size; an index would be migration 0011 |
