#!/usr/bin/env bash
# One command to put the demo back to its start (DEMO_SCRIPT.md). Synthetic data; the reset itself is Simulated.
#
#   scripts/demo-reset.sh                         # API at $API (default http://localhost:8000), demo mode on
#   API=https://<app>.azurewebsites.net DEMO_OTP=<code> scripts/demo-reset.sh
#   scripts/demo-reset.sh --today 2026-12-27      # pin the demo's "today" (expiry dates are relative to it)
#   DEMO_MODE=true DATABASE_URL=postgresql://...local... scripts/demo-reset.sh --db   # a disposable database only
#
# API mode signs in as the demo admin and calls POST /v1/demo/reset: it takes every route lock, so it is safe while
# phones and the dashboard are connected, and they all get `demo.reset` and re-fetch. Use it for rehearsals.
# --db migrates and seeds straight into DATABASE_URL (no server needed). It needs DEMO_MODE=true, refuses Supabase,
# and the seed itself refuses a database whose demo tenant is not marked synthetic or that holds a real tenant.
# The API needs DEMO_MODE=true and DEMO_RESET_ENABLED=true on the server.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
mode=api
today=""
while [ $# -gt 0 ]; do
  case "$1" in
    --db) mode=db ;;
    --today) today="${2:?--today needs a date, e.g. 2026-12-27}"; shift ;;
    -h|--help) sed -n 2,12p "$0"; exit 0 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

if [ "$mode" = db ]; then
  url="${DATABASE_URL:?set DATABASE_URL to a disposable Postgres}"
  case "$url" in
    *supabase*) echo "Refusing: DATABASE_URL points at Supabase. Use the API mode against a demo-mode server." >&2; exit 3 ;;
  esac
  if [ "${DEMO_MODE:-}" != true ]; then
    echo "Refusing: set DEMO_MODE=true for this run (the seed refuses too, and refuses any database whose demo tenant" >&2
    echo "is not marked synthetic, or that holds a real tenant on a first seed)." >&2
    exit 3
  fi
  cd "$root/backend"
  uv run alembic upgrade head
  if [ -n "$today" ]; then uv run python -m app.seed.load --today "$today"; else uv run python -m app.seed.load; fi
  exit 0
fi

api="${API:-http://localhost:8000}"
api="${api%/}"
phone="${DEMO_ADMIN_PHONE:-+919000000001}"
otp="${DEMO_OTP:-123456}"

json() { python3 -c "import json,sys; d=json.load(sys.stdin); print($1)"; }

ready="$(curl -sS -o /dev/null -w '%{http_code}' "$api/v1/readyz" || true)"
if [ "$ready" != 200 ]; then
  echo "The API at $api is not ready (readyz: ${ready:-no answer}). Is it running, is the database reachable, and are its migrations at head (alembic upgrade head)?" >&2
  exit 1
fi

token="$(curl -fsS -X POST "$api/v1/auth/otp/verify" -H 'Content-Type: application/json' \
  -d "{\"phone\": \"$phone\", \"code\": \"$otp\"}" | json "d['token']")" || {
  echo "Sign-in as the demo admin failed. Is DEMO_MODE=true on the server, and DEMO_OTP the server's code?" >&2
  exit 1
}

query=""
[ -n "$today" ] && query="?today=$today"
# p88: when the server sets DEMO_RESET_SECRET, export the same value here; it is sent as X-Demo-Reset-Secret.
secret_header=()
[ -n "${DEMO_RESET_SECRET:-}" ] && secret_header=(-H "X-Demo-Reset-Secret: $DEMO_RESET_SECRET")
out="$(curl -sS -w '\n%{http_code}' -X POST "$api/v1/demo/reset$query" -H "Authorization: Bearer $token" \
  ${secret_header[@]+"${secret_header[@]}"} -H "Idempotency-Key: $(python3 -c 'import uuid; print(uuid.uuid4())')")"
code="${out##*$'\n'}"
body="${out%$'\n'*}"
if [ "$code" != 200 ]; then
  echo "Reset refused ($code). The server needs DEMO_MODE=true and DEMO_RESET_ENABLED=true, and a synthetic demo tenant. $body" >&2
  exit 1
fi
echo "$body" | json "'Demo reset (Simulated, synthetic data) for ' + d['today'] + ': ' + ', '.join(f'{k} {v}' for k, v in d['counts'].items())"
