# Task 32a: QA findings and what was done (10 and 11 Dec)

Full read-only reviews of `backend/`, `web/` and `android/` by fresh reviewers in a clean checkout (tracked files only, so no
`.env` in reach). Every backend and web finding was then checked in the code. Android findings are only listed, for the
Android half of task 32. States: **fixed** (with a test), **listed** (real, not fixed here, with the reason),
**rejected**, **verifying**.

## Backend
| # | Finding | Severity | State |
|---|---|---|---|
| B1 | A demo-panel bill leaves the customer's heard words in the counter pool, so the next customer's payment gets the wrong question (fallback at 0:20 breaks 0:38) | major | **fixed**: a demo line takes the pooled words with it, unless its bill is flagged (`test_a_demo_line_takes_the_words_it_stands_in_for`). Listed: after the owner edits a flagged Auto bill, its words stay up to 2 minutes; the worst case is one confirm question, never a silent save. A demo line takes every pooled word, so the next customer waits for that bill (cue in DEMO_SCRIPT) |
| B2 | Units already reserved for an approved move are still counted at risk; the KPI is too high and the next cycle over-asks | major | **fixed**: `RouteTwin.at_risk_units` = unsold minus reserved, used by the agent, the dashboard and the Stock tab (`test_approved_stock_is_not_at_risk_again`, `test_the_shops_own_sales_cover_what_a_move_leaves_behind`). The story numbers are unchanged. Listed: with two lots of one item in a shop, the later lot still counts the earlier one's reserved units as sold first, so it can look a few units too high until pick-up. The seed has no such shop |
| B3 | Once the wall clock passes the pinned van day, every new request is born expired and the agent can't finish a cycle (a default reset today breaks on 15 Dec) | major | **fixed**: `answer_by` gives 12 hours when the van day has already begun on the real clock; nothing changes otherwise (`test_offers_stay_open_when_the_clock_is_past_the_pinned_van_day`) |
| B4 | The accountant can read shops' selling rates through reorder lines (`reason`, `days_of_cover`) | major (minimal data) | **fixed**: the accountant still sees the orders and their money; `reason` is empty and `days_of_cover` null for that role (`test_reorder_suggestion_respects_budget_and_owner_sends_it`). No contract change |
| B5 | Counter chatter the language model correctly reads as "no items" is recorded as "the language model didn't answer" | minor, visible | **fixed**: model "no items" plus rules "no items" is an answer, not a fallback. The rules still catch an order the model missed (`test_chatter_the_model_reads_as_no_items_is_not_a_fallback`) |
| B6 | A same-key retry that waited on the route lock can answer 500 (ORM user expired by the rollback) | minor | **fixed**: reproduced as a real 500 on the owner's answer; also guarded on khata (`test_a_retry_that_waits_on_the_lock_gets_the_stored_answer_not_a_500`) |
| B7 | With the day pinned ahead, the weekly report misses live bills, and seeded bills sort above a live one | minor | **listed**: only when the day is pinned away from the real date. Record the video with a plain reset (today), and reset on 27 Dec itself |

## Web
| # | Finding | Severity | State |
|---|---|---|---|
| W1 | The route book can stick on "planning" after Run agent: the first read isn't cancelled by the live events | major | **fixed**: a first read in flight is followed by one more read, and a burst of events is one refetch (`refresh.ts`, `refresh.test.ts`, `p32.spec.ts`) |
| W2 | No handshake timeout on the live socket, so the SSE fallback can take minutes; events between the first reads and `ready` are lost | major | **fixed**: an unopened socket is given up after 6 s, so the fallback is live in about 15 s; the first `ready` reads the pages again (`p32.spec.ts`) |
| W3 | The sign-in page prints the demo code 123456, which is wrong where `DEMO_OTP` is changed; five wrong tries lock that phone for 10 minutes | major, deploy only | **listed, human decision**: keep `DEMO_OTP=123456` or change the hint. Removing it here could lock judges out of the demo. DEPLOY.md section 3 now says so |
| W4 | One failed background read replaces a working page with a full error, and nothing heals it | major | **fixed**: a page shows its error only when it has nothing to show, and each server ping (15 s) tries failed reads again (`refresh.test.ts`, `p32.spec.ts`) |
| W5 | The Day book prints raw step keys (`deliver`, `explain`) | minor | **fixed**: `deliver` is Routed, `explain` is Asked (`agent.test.ts`) |
| W6 | The last-sale line survives a demo reset | minor | **fixed** (`p32.spec.ts`) |
| W7 | The accountant's Overview says the agent never ran | minor | **fixed**: it says the trace is not shown for this role (`p32.spec.ts`, `docs/screens/p32/`) |
| W8 | The lot drawer's planned moves lack the Simulated tag | minor (AGENTS.md section 5) | **fixed**: the tag shows when the move is Simulated (no test of its own) |
| W9 | The claim slip shows a skeleton forever when its read fails | minor | **fixed**: an error with Try again (no test of its own) |
| W10 | Keyboard focus is lost when a sheet opened without a trigger closes | minor | **fixed** for sheets and dialogs: `return-focus.ts` (`p32.spec.ts`) |
| W11 | The `online` event can open a second socket while one is connecting | minor | **fixed**: no second connect while one is on its way (no test of its own) |
| W12 | After 12 h the laptop is signed out with no word; the checklist doesn't say to sign in again | minor | **fixed in the docs**: DEPLOY.md section 5 and DEMO_SCRIPT say to sign the laptop in again that day |
| W13 | DEMO_SCRIPT points at things the dashboard shows elsewhere | minor (docs) | **fixed in the docs**: DEMO_SCRIPT 1:00 and F10 |
| W14 | Found while fixing B2: the dashboard worked out "won't sell" with the same wrong formula on the twin and the lots page | major | **fixed**: one `unsoldOf` in `lib/twin.ts` (`twin.test.ts`) |

## Android: fixed in task 32b (`p32b-android-fixes`, on Daivik's Mac), not edited here
| # | Finding | Severity | Where |
|---|---|---|---|
| A1 | The app crashes when the network drops while **Sarvam** listens (`closeReason.await()` rethrows inside the catch). The default Device engine is not affected. Fix: `runCatching` around it, then `ensureActive()`; send a `Fallback` on a clean server close | major | `feature/counter/.../speech/SarvamSpeechEngine.kt:185-193` |
| A2 | **Consent:** the mic can open without a Start tap. Auto listening, then Manual without Stop, then Auto again; or sign-out while listening, then the next owner opens Counter. `watchGates` reports `NoConsent` for all of them and that reason restarts by itself. Until fixed: always tap Stop before Manual or sign-out | major | `feature/counter/.../CounterService.kt:173-186`, `ui/CounterScreen.kt:164-171, 226-229` |
| A3 | **Money:** the hidden Manual screen keeps taking payments while Auto is on, so the next Manual bill can show an old payment; offline, the server's `payment_used` is treated as Sent and that bill is lost | major | `feature/counter/.../ui/ManualViewModel.kt:134-154`, `core/data/.../outbox/OutboxSender.kt:98, 110` |
| A4 | **Money:** an unanswered PhonePe, Paytm or BHIM alert disappears when another payment arrives (`unverified = null` in both reducers) | minor on stage, major for a shop | `feature/counter/.../data/CounterState.kt:275, 278` |
| A5 | Hold-to-talk (Manual, Khata) has no fallback when the on-device language pack is missing (errors 12 and 13); Auto has one | minor | `feature/counter/.../speech/HoldToTalkEngine.kt:86-96` |
| A6 | In Auto the app can hear its own spoken question and post it to `/heard` | minor, beat F2 | `feature/counter/.../ui/CounterScreen.kt:705-711`, `ui/OneTap.kt:163-167` |

Device checks for the S24: the Listen button (no manifest `<queries>` for the TTS service); two equal payments from the same
payer within 2 minutes (the alert hash may count them once); both `assembleDemo` builds (R8 on), since CI builds only debug.
