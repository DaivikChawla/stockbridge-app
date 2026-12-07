#!/usr/bin/env bash
# Failure drills without devices (task 31, docs/FAILURE_DRILLS.md). Each drill is a set of tests; a skipped test is a
# failed drill (the database tests skip without TEST_DATABASE_URL, which would look green).
#
#   TEST_DATABASE_URL=postgresql://...throwaway... scripts/run-drills.sh            # backend drills
#   TEST_DATABASE_URL=... scripts/run-drills.sh --android                            # plus the app's unit tests
#
# Never point TEST_DATABASE_URL at Supabase: the suite drops the schema (tests/conftest.py refuses it too).
set -uo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
: "${TEST_DATABASE_URL:?set TEST_DATABASE_URL to a disposable Postgres (never Supabase)}"
android=false
[ "${1:-}" = "--android" ] && android=true

T=tests
declare -a NAMES=(
  "a offline sale, outbox, sync"
  "b owner declines, re-plan"
  "c bill doesn't add up, one tap"
  "d Sarvam down, on-device speech"
  "e LLM down, rule parser"
  "f dashboard stream drop, resume"
  "g shop closed, owners re-approve"
)
declare -a TESTS=(
  "$T/test_failure_drills.py::test_a_sale_sent_late_from_the_outbox_is_a_recovery $T/test_counter.py::test_manual_bill_with_its_notification_is_not_billed_twice"
  "$T/test_agent_cycle.py::test_a4_remembers_declines_and_caps_across_cycles $T/test_demo_story.py::test_every_demo_beat_happens_on_cue $T/test_agent.py::test_decline_is_remembered_and_replanned"
  "$T/test_counter.py::test_two_packs_fit_asks_one_question_then_saves $T/test_counter.py::test_nothing_fits_is_flagged_and_stock_is_untouched $T/test_failure_drills.py::test_a_bill_settled_by_one_tap_is_a_recovery"
  "$T/test_counter.py::test_sarvam_failure_falls_back_to_device_text_and_traces_it"
  "$T/test_counter.py::test_llm_down_falls_back_to_rules_and_says_so_in_the_trace $T/test_capture_parse.py::test_llm_failure_falls_back_to_rules $T/test_failure_drills.py::test_llm_down_shows_on_the_list_newest_first"
  "$T/test_realtime.py::test_resume_after_disconnect_has_no_gaps $T/test_realtime.py::test_resync_when_the_gap_cannot_be_replayed $T/test_realtime.py::test_sse_stream_and_resume $T/test_realtime.py::test_slow_consumer_is_closed_and_can_resume"
  "$T/test_failed_stop_approval.py $T/test_agent_cycle.py::test_a5_failed_stop_asks_owners_for_next_van_day_or_cancels $T/test_delivery_confirm.py::test_a_failed_drop_keeps_the_units_in_the_van_and_asks_both_owners"
)

fail=0
results=()
cd "$root/backend"
for i in "${!NAMES[@]}"; do
  # shellcheck disable=SC2086
  out="$(uv run pytest -q -rs ${TESTS[$i]} 2>&1)"
  code=$?
  summary="$(printf '%s\n' "$out" | tail -1)"
  if [ $code -ne 0 ] || printf '%s' "$summary" | grep -q skipped || ! printf '%s' "$summary" | grep -q passed; then
    results+=("FAIL  ${NAMES[$i]}  ($summary)"); fail=1
  else
    results+=("pass  ${NAMES[$i]}  ($summary)")
  fi
done

if $android; then
  cd "$root/android"
  if ./gradlew -q :core:data:testDebugUnitTest --tests '*OutboxSenderTest' \
      :feature:counter:testDebugUnitTest --tests '*CounterRepositoryTest' --tests '*CounterReducerTest' \
      --tests '*DeviceRestartGuardTest' --tests '*SarvamBindingTest' >/dev/null 2>&1; then
    results+=("pass  a+d app side: outbox sender, queued sale, device recogniser guards (unit tests)")
  else
    results+=("FAIL  a+d app side (run the gradle command in this script for details)"); fail=1
  fi
fi

printf '%s\n' "${results[@]}"
exit $fail
