#!/usr/bin/env bash
# Print live events from the API as they happen (demo and debugging). Follows the SSE stream, which carries the
# same events, projected the same way, as the WebSockets.
#
# Usage:
#   scripts/tail-events.sh --route <route_id> [--phone +919000000001] [--after <seq>]
#   scripts/tail-events.sh --shop  <shop_id>  [--phone <owner phone>]  [--after <seq>]
#   STOCKBRIDGE_TOKEN=<jwt> scripts/tail-events.sh --route <route_id>
#
# Options:
#   --api URL     API base (default $STOCKBRIDGE_API or http://localhost:8000)
#   --phone P     sign in with the simulated demo OTP (demo mode only; code $DEMO_OTP or 123456)
#   --after N     replay events after seq N first (default: only new events)
#   --raw         print the raw JSON of each event
# Without --phone or STOCKBRIDGE_TOKEN it signs in as the seeded demo admin (+919000000001).
# Output: seq  time  type  entity  entity_id  data (jq makes it prettier when installed).
set -euo pipefail

api="${STOCKBRIDGE_API:-http://localhost:8000}"
kind="" id="" phone="" after="" raw=false
while [ $# -gt 0 ]; do
  case "$1" in
    --route) kind=routes; id="$2"; shift 2 ;;
    --shop) kind=shops; id="$2"; shift 2 ;;
    --api) api="$2"; shift 2 ;;
    --phone) phone="$2"; shift 2 ;;
    --after) after="$2"; shift 2 ;;
    --raw) raw=true; shift ;;
    -h|--help) sed -n '2,18p' "$0"; exit 0 ;;
    *) echo "unknown option: $1 (see --help)" >&2; exit 1 ;;
  esac
done
[ -n "$kind" ] || { echo "pass --route <id> or --shop <id> (see --help)" >&2; exit 1; }
command -v curl >/dev/null || { echo "curl is required" >&2; exit 2; }

token="${STOCKBRIDGE_TOKEN:-}"
if [ -z "$token" ]; then
  phone="${phone:-+919000000001}"
  body=$(printf '{"phone":"%s","code":"%s"}' "$phone" "${DEMO_OTP:-123456}")
  resp=$(curl -fsS -X POST "$api/v1/auth/otp/verify" -H 'Content-Type: application/json' -d "$body") || {
    echo "sign-in failed for $phone at $api (is the API running in demo mode?)" >&2; exit 1; }
  token=$(printf '%s' "$resp" | python3 -c 'import json,sys; print(json.load(sys.stdin)["token"])')
fi

url="$api/v1/$kind/$id/events/stream"
[ -n "$after" ] && url="$url?after_seq=$after"
have_jq=false
command -v jq >/dev/null && have_jq=true

echo "Following $kind/$id at $api (Ctrl-C to stop)" >&2
# The token goes in a header, never in the URL. curl -N: print each line as it arrives.
curl -fsSN "$url" -H "Authorization: Bearer $token" -H 'Accept: text/event-stream' | while IFS= read -r line; do
  case "$line" in
    "event: ready"*|"event: resync"*|"event: error"*) evt="${line#event: }" ;;
    "event: "*) evt="${line#event: }" ;;
    "data: "*)
      data="${line#data: }"
      case "${evt:-}" in
        ping) ;;
        ready|resync|error) echo "-- $evt $data" >&2 ;;
        *)
          if $raw; then
            echo "$data"
          elif $have_jq; then
            printf '%s\n' "$data" | jq -r '"\(.seq)\t\(.occurred_at[11:19])\t\(.type)\t\(.entity)\t\(.entity_id)\t\(.data|tojson)"'
          else
            printf '%s\n' "$data" | python3 -c 'import json,sys
e=json.load(sys.stdin)
print(f"{e[\"seq\"]}\t{e[\"occurred_at\"][11:19]}\t{e[\"type\"]}\t{e[\"entity\"]}\t{e[\"entity_id\"]}\t{json.dumps(e[\"data\"], ensure_ascii=False)}")'
          fi ;;
      esac ;;
  esac
done
