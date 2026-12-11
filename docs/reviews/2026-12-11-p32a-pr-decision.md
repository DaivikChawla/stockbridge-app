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
