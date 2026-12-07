# FAILURE_DRILLS: what breaks on stage, how it recovers, where it shows

**Status:** task 31 part a, 7 Dec 2026. Run without devices on a throwaway Postgres on the T7 (never Supabase):
```bash
TEST_DATABASE_URL=postgresql://postgres@localhost:5437/sbtest scripts/run-drills.sh --android
```
A skipped test counts as a failed drill. Part b (the S24, a second phone, real UPI, real speech, airplane mode) is
for the team: each drill's last column says what still needs the device run.

**Where a recovery shows.** Capture and sync recoveries go into the event log as `agent.step` lines and show on the
dashboard's **Day book → Recoveries** list (new in task 31, `GET /v1/routes/{id}/recoveries`, office roles only, no
words or amounts). The agent's own recoveries (declines, failed stops) are lines of the agent cycle's trace on the
Day book and the route book. Screens: `docs/screens/p31/daybook-recoveries-{1440,390}-{light,dark}.png`.

## Results (7 Dec, local API on a throwaway Postgres, port 5437)

| Drill | What breaks | Recovery a person sees | In the trace | Proof (tests) | Result | Still needs the S24 |
|---|---|---|---|---|---|---|
| **a** Offline sale | No network during a sale | Bill "Waiting to send", then "Sent"; the dashboard gets the sale on reconnect; a lost answer is resent with the same key and makes no second bill | Recoveries: "The phone was offline. The sale waited in its outbox and arrived on reconnect." (a sale whose phone time is over 2 min old: a delayed arrival; a short outage, like the 35 s beat F6, shows only as the sale arriving, and a phone clock 2 min fast would show a false one) | `test_failure_drills.py::test_a_sale_sent_late…`, `test_counter.py::test_manual_bill_with_its_notification_is_not_billed_twice`; app: `OutboxSenderTest`, `CounterRepositoryTest.offlineTheWordsAndThePaymentBecomeOneQueuedSale`, `CounterReducerTest.offlineAPaymentHeldThenQueuedSaysWillSend` | pass | Beat F6: airplane mode on the S24, Manual, Tata Salt cash ₹28, airplane off; exactly one bill |
| **b** Owner declines | Mahaveer says No to Bournvita; Manjunatha takes only 3 | Re-plan once the round is answered; Sri Sai not asked again; the no is remembered for 14 days | Cycle trace: "Re-planning round 2…", "Sri Sai Super Mart already agreed… not asking again", "Remembered: won't offer it to them for 14 days" | `test_demo_story.py::test_every_demo_beat_happens_on_cue`, `test_agent_cycle.py::test_a4…`, `test_agent.py::test_decline_is_remembered_and_replanned` | pass | Answers tapped on phone 2 and the dashboard sheet, live |
| **c** Bill doesn't add up | ₹30 fits two ways (Surf ₹10 or ₹20); nothing fits | One question with two big buttons; a bill that fits nothing is flagged, never saved on a guess | Recoveries: "The bill didn't add up on its own. The owner settled it with one tap." | `test_counter.py::test_two_packs_fit…`, `::test_nothing_fits…`, `test_failure_drills.py::test_a_bill_settled_by_one_tap…` | pass | Beat F2 on the S24 with real speech |
| **d** Sarvam down | No key, a refused socket or a stream error | The socket stays open and tells the phone to use its own recogniser; the sale goes on | Recoveries: "Sarvam speech was unavailable, so the phone's own recogniser took over." | `test_counter.py::test_sarvam_failure_falls_back_to_device_text_and_traces_it`; app: `DeviceRestartGuardTest`, `SarvamBindingTest` | pass | Real handset recogniser on the S24 with Sarvam blocked |
| **e** LLM down | NIM times out or errors | The rule parser reads the words; the bill still closes | Recoveries: "The language model didn't answer, so the rule parser read the words." | `test_counter.py::test_llm_down_falls_back…`, `test_capture_parse.py::test_llm_failure_falls_back_to_rules`, `test_failure_drills.py::test_llm_down_shows_on_the_list…` | pass | None (server side) |
| **f** Dashboard socket drop | WebSocket closes or stalls | Top bar shows Reconnecting, then Live; the client resumes after its last `seq` with no gap, or re-fetches on `resync`; SSE after two failed sockets | Not an agent action: the Live indicator is the visible part | `test_realtime.py::test_resume_after_disconnect_has_no_gaps`, `::test_resync_when_the_gap_cannot_be_replayed`, `::test_sse_stream_and_resume`, `::test_slow_consumer_is_closed_and_can_resume` | pass | Wi-Fi off and on on the laptop with the deployed API |
| **g** Shop closed | The driver reports a stop closed | Units stay in the van; both owners are asked for the next van day (ADR-030); a no cancels the move | Cycle trace lines for the failed stop and the owners' answers; the delivery view lists who is waiting | `test_failed_stop_approval.py` (16), `test_agent_cycle.py::test_a5_failed_stop…`, `test_delivery_confirm.py::test_a_failed_drop_keeps_the_units…` | pass | Driver's Problem at this shop on phone 3, owners' cards on the S24 and phone 2 |

Output of the last run (`scripts/run-drills.sh`):
```
pass  a offline sale, outbox, sync  (2 passed)
pass  b owner declines, re-plan  (3 passed)
pass  c bill doesn't add up, one tap  (3 passed)
pass  d Sarvam down, on-device speech  (1 passed)
pass  e LLM down, rule parser  (5 passed)
pass  f dashboard stream drop, resume  (4 passed)
pass  g shop closed, owners re-approve  (18 passed)
```
The app-side unit tests run with `--android` (the `testDebugUnitTest` gate in the PR covers them too).

## Reset
`scripts/demo-reset.sh` (API mode, demo admin, all route locks) brings back the DEMO_SCRIPT start. Checked twice on a
throwaway Postgres after an agent cycle: the 29 demo tables are identical (minus wall-clock columns and the reset's
own idempotency receipt), and the route's event cursor keeps counting up (26 → 27 → 28) so phones and the dashboard
re-fetch instead of replaying. Pinned by `backend/tests/test_demo_story.py::test_reset_twice_gives_identical_state`.
