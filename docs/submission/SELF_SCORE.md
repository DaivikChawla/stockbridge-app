# SELF_SCORE: every line of the criteria, scored honestly (12 Dec 2026)

Scale from `playbook/CRITERIA.md`: **0** missing, **1** claimed, **2** shown with evidence. Scored by the task 33a run on 12 Dec, after the deploy but before the video and the S24 run, so several lines say what moves them to 2. Paths are relative to the repo root.

**Summary:** no line is at 0. 20 lines at 2, 9 at 1. The 1s come from four gaps: no S24 footage or video yet, no real-clip speech eval, no field interviews, and business numbers that are our estimates. The deploy is done (T1).

## A. Technical dimension
| # | Criterion | Score | Evidence | What makes it a 2 |
|---|---|---|---|---|
| T1 | Architecture | **2** | Monorepo; one generated contract (`backend/openapi.json`, `scripts/gen-api-clients.sh`); event outbox and live updates to three surfaces; outbox on the phones; [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) with a diagram; CI per folder (`.github/workflows/`); deployed since 12 Dec: dashboard https://stockbridge-three.vercel.app (Vercel), API https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz (Azure App Service, Postgres on Supabase), [`docs/DEPLOY.md`](../DEPLOY.md) | Done. The rubric names a `.tech` domain; the dashboard is on its `vercel.app` address |
| T2 | Quality of AI | **1** | Checksum, parsers and planner measured in [`backend/evals/results/REPORT.md`](../../backend/evals/results/REPORT.md) (synthetic: 46 to 0 saved wrong without warning of 224, 216 of 224 saved right; backtest −96% over 200 shops for a year); parser ceiling 0 of 30 wrong; latency in [`docs/PERF.md`](../PERF.md); eval page in the dashboard ([`docs/screens/p29/evals-1440-light.png`](../screens/p29/evals-1440-light.png)) | The speech eval on the team's real recorded clips (`playbook/HUMAN_NEEDED.md`, Parv). The rubric names it |
| T3 | Working prototype | **1** | The dashboard and API are live (T1). The full flow runs on the emulator and the web: counter ([`docs/screens/android/shop/37-counter-basket-paid-light.png`](../screens/android/shop/37-counter-basket-paid-light.png)), offer ([`docs/screens/android/shop/p22/offer.png`](../screens/android/shop/p22/offer.png)), route book ([`docs/screens/p30/book-1440-light.png`](../screens/p30/book-1440-light.png)), delivery re-plan ([`docs/screens/android/delivery/p26/today-replan-dark.png`](../screens/android/delivery/p26/today-replan-dark.png)); every beat pinned by `backend/tests/test_demo_story.py`; 7 of 7 failure drills ([`docs/FAILURE_DRILLS.md`](../FAILURE_DRILLS.md)) | The DEMO_SCRIPT run on the S24 with no crash, and the 3-minute video (`video/FOOTAGE.md`) |
| T4 | Innovation | **2** | Payment as checksum (`backend/capture/checksum.py`, `backend/tests/test_capture_checksum.py`); batch-level twin (`backend/twin/twin.py`); refusal with a brand claim ([`docs/screens/p28/agent-refused-1440-light.png`](../screens/p28/agent-refused-1440-light.png)); shop-to-shop clearance; competitor table in [`docs/research/MARKET.md`](../research/MARKET.md) section 5; deck slide 8 | |

### Agentic AI (the booklet's verbs)
| # | The agent must… | Score | Evidence |
|---|---|---|---|
| A1 | pursue a goal over many steps | **2** | One cycle in the Day book: saw, refused, planned, asked, heard, re-planned, committed, routed ([`docs/screens/p30/daybook-1440-light.png`](../screens/p30/daybook-1440-light.png)); `backend/tests/test_agent_cycle.py` |
| A2 | plan | **2** | OR-Tools CP-SAT with budgets, selling speed and expiry (`backend/planner/planner.py`); "5 moves planned in 5 ms" in the Day book; solve times in [`docs/PERF.md`](../PERF.md) |
| A3 | act in external systems | **2** | Offers on owners' phones ([`docs/screens/android/shop/p22/inbox.png`](../screens/android/shop/p22/inbox.png)); route to the delivery app; document drafts ([`docs/screens/p29/documents-1440-light.png`](../screens/p29/documents-1440-light.png)); Tally export (Simulated). Lyzr is wired but not run live, so it is not claimed |
| A4 | keep memory of the case | **2** | Per-shop memory of a no or "only some" (`backend/tests/test_agent_rules.py`); Mahaveer's no remembered and Sri Sai not asked again (`backend/tests/test_demo_story.py`); "Not asked again 0" on the route book |
| A5 | recover when something fails | **2** | No → re-plan; one-tap question ([`docs/screens/android/shop/35-counter-two-baskets-light.png`](../screens/android/shop/35-counter-two-baskets-light.png)); outbox ([`docs/screens/android/shop/40-counter-offline-queued-light.png`](../screens/android/shop/40-counter-offline-queued-light.png)); LLM down → rule parser (REPORT.md: 47 fallbacks); Recoveries list ([`docs/screens/p31/daybook-recoveries-1440-light.png`](../screens/p31/daybook-recoveries-1440-light.png)); 7 drills |
| A6 | seek human approval before money, legal or personal data | **2** | Both owners' yes before any move ([`docs/screens/p28/approvals-1440-light.png`](../screens/p28/approvals-1440-light.png)); documents are drafts; consent screens ([`docs/screens/android/shop/06-consent-mic-light.png`](../screens/android/shop/06-consent-mic-light.png), [`docs/screens/android/shop/12-consent-data-light.png`](../screens/android/shop/12-consent-data-light.png)) |
| A7 | go well beyond answering questions | **2** | It acts across shops, a van and documents, and a person approves each step: A1 to A6 together |

### Conditions every solution works within
| # | Condition | Score | Evidence | What makes it a 2 |
|---|---|---|---|---|
| C1 | Voice-first, vernacular, code-mixed | **1** | English UI with a Hindi switch ([`docs/screens/android/shop-home-hi-dark.png`](../screens/android/shop-home-hi-dark.png), [`docs/screens/c1/settings-language-390-hindi-light.png`](../screens/c1/settings-language-390-hindi-light.png)); Hindi, English and Hindi-English lines in the parser eval (REPORT.md) | Speech on real clips (T2) and the spoken sale in the video |
| C2 | Limited literacy | **2** | Icons with words, pack photos, one-tap baskets ([`docs/screens/android/shop/35-counter-two-baskets-light.png`](../screens/android/shop/35-counter-two-baskets-light.png)); a big stepper on offers; read-aloud button on the offer ([`docs/screens/android/shop/p22/offer.png`](../screens/android/shop/p22/offer.png)) | |
| C3 | Entry-level Android, patchy connectivity | **2** | Outbox for sales, approvals and confirmations ([`docs/screens/android/shop/40-counter-offline-queued-light.png`](../screens/android/shop/40-counter-offline-queued-light.png), [`41-counter-offline-delivered-light.png`](../screens/android/shop/41-counter-offline-delivered-light.png)); min SDK 29; SSE fallback when sockets are blocked. Low-end phones are **not** claimed: not tested | |
| C4 | Assisted path through a JanAI Café | **2** | Helper setup ([`docs/screens/android/shop/04-helper-shop-light.png`](../screens/android/shop/04-helper-shop-light.png), [`05-helper-owner-present-light.png`](../screens/android/shop/05-helper-owner-present-light.png), [`17-handoff-light.png`](../screens/android/shop/17-handoff-light.png)); weekly stock check ([`docs/screens/android/shop/p23/check-dark.png`](../screens/android/shop/p23/check-dark.png)) | |
| C5 | Explicit consent, limited data | **2** | Consent screens (A6); audio never stored ([`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) section 8); the privacy suite signs in as one shop and tries to read another's sales every way it can (`backend/tests/test_privacy.py`) | |
| C6 | Mock integrations clearly labelled | **2** | "Simulated" tags on screen ([`docs/screens/p30/book-1440-light.png`](../screens/p30/book-1440-light.png)); the README's [Simulated integrations](../../README.md#simulated-integrations) table | |

## B. Entrepreneurial dimension
| # | Criterion | Score | Evidence | What makes it a 2 |
|---|---|---|---|---|
| E1 | Problem relevance | **1** | Cited desk research only ([`docs/research/MARKET.md`](../research/MARKET.md) sections 2 and 6; deck slide 2). The team decided on 26 Nov not to do field interviews | Interviews with kirana owners and distributors, with quotes. Not possible before 15 Dec (exams); planned in Bengaluru before the finale (form field 7) |
| E2 | Market | **1** | Bottom-up by shop: 1.3 crore × 30% reachable × ₹1,800 = ₹702 Cr India, ~₹15.4 Cr Punjab (MARKET.md section 8; deck slide 9). Every input cited or labelled | The 30% reach is our untested assumption; a route-level count (shops per route × routes × distributors) is not built |
| E3 | Business model | **1** | ₹150 per active shop a month (our estimate), ONDC's ₹200–250 brand spend as support, the ROI check that says small distributors don't pay back (MARKET.md section 4; deck slide 10) | A distributor's own write-off figure or a letter of intent |
| E4 | Scalability | **1** | The route as the unit and what changes at 1,000 routes ([`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) section 13); cost per shop section 12, all indicative; local timings in [`docs/PERF.md`](../PERF.md) | Measured cost per shop (speech hours and LLM tokens on real use) |
| E5 | Job creation | **1** | Helper mode is built (C4); helper pay ₹100 + ₹150 per active shop, about ₹12,750 a month part-time (our estimate, MARKET.md section 9; deck slide 11) | Pay rates tested with a JanAI Café or helpers |

## C. Demo moments
| # | Moment | Score | Evidence | What makes it a 2 |
|---|---|---|---|---|
| C-1 | Spoken sale, UPI notification, bill saves itself | **1** | Emulator: heard, two baskets, paid ([`docs/screens/android/shop/33-counter-heard-light.png`](../screens/android/shop/33-counter-heard-light.png), [`37-counter-basket-paid-light.png`](../screens/android/shop/37-counter-basket-paid-light.png)), with a Simulated payment | A real UPI notification on the S24, recorded (F02, F03 in `video/FOOTAGE.md`) |
| C-2 | Ambiguous bill, one tap | **2** | [`docs/screens/android/shop/35-counter-two-baskets-light.png`](../screens/android/shop/35-counter-two-baskets-light.png), [`36-counter-basket-chosen-light.png`](../screens/android/shop/36-counter-basket-chosen-light.png); `backend/tests/test_capture_checksum.py` | |
| C-3 | Refuses the bread, drafts a brand claim | **2** | [`docs/screens/p28/agent-refused-1440-light.png`](../screens/p28/agent-refused-1440-light.png); `backend/tests/test_demo_story.py` | |
| C-4 | "Only 3", re-plan without asking Sri Sai again | **2** | `backend/tests/test_demo_story.py`; Day book round 2; "Not asked again" on the route book ([`docs/screens/p30/book-1440-light.png`](../screens/p30/book-1440-light.png)) | |
| C-5 | Delivery re-orders live; driver confirms; dashboard updates | **2** | [`docs/screens/android/delivery/p26/today-replan-dark.png`](../screens/android/delivery/p26/today-replan-dark.png), [`docs/screens/android/shop/p26/count-confirm-light.png`](../screens/android/shop/p26/count-confirm-light.png); [`docs/screens/c4/delivery-second-leg-1440-light.png`](../screens/c4/delivery-second-leg-1440-light.png) | |
| C-6 | Airplane mode, sale, sync | **2** | Emulator: [`docs/screens/android/shop/40-counter-offline-queued-light.png`](../screens/android/shop/40-counter-offline-queued-light.png), [`41-counter-offline-delivered-light.png`](../screens/android/shop/41-counter-offline-delivered-light.png); drill in [`docs/FAILURE_DRILLS.md`](../FAILURE_DRILLS.md). Not yet on the S24 | |
| C-7 | Impact page and eval results, labelled | **2** | [`docs/screens/p29/evals-1440-light.png`](../screens/p29/evals-1440-light.png), [`docs/screens/p29/whatif-with-1440-light.png`](../screens/p29/whatif-with-1440-light.png) | |

## Lines at 0
None.

## Quick fixes made in this task
- README: the test count was 273 (5 Dec); it is 427 (11 Dec). Added the judges' summary, links, architecture, the Simulated integrations table and the AI tools used.
- Deck and voice-over: every number labelled the same way as MARKET.md and REPORT.md.
- 12 Dec, after the deploy: live dashboard and API links in the README, the deck and the form; T1 raised to 2.
- 12 Dec, after the Codex judge pass (`docs/reviews/2026-12-12-p33a-judge-codex.md`): the checksum claim now shows its 1 or 2 residual wrong bills; the onboarding payback corrected to about 4 months (₹283 per active shop); "most payments by UPI" replaced by the cited 61%; "routes never wait on each other" removed; the selling-rate window stated (14 full days); slide 4 no longer says the video already has S24 footage; slide 5's day-book picture is labelled as an earlier run.

## Not quick, and who does it
| Gap | Moves | Who |
|---|---|---|
| ~~Deploy the server and the dashboard~~ Done 12 Dec (Azure App Service, Vercel) | T1 | Daivik |
| Release APKs pointed at the deployed server, on a public link | T3 | Daivik |
| S24 run of DEMO_SCRIPT and the footage in `video/FOOTAGE.md` | T3, C-1, C1 | Amogh, Daivik, Parv |
| Record the team clips and run the speech eval | T2, C1 | Parv |
| Two or three distributor conversations, even by phone | E1, E3 | Any of the team, after submission |
