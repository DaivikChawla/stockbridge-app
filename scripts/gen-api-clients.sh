#!/usr/bin/env bash
# Generate the API clients from backend/openapi.json:
#   web:     openapi-typescript -> web/src/lib/api/
#   Android: kotlinx.serialization models -> android/core/model
# Stub: prompt 12 generates openapi.json from FastAPI and fills this in.
set -euo pipefail
echo "gen-api-clients: not set up yet. Prompt 12 adds openapi.json and the generators." >&2
exit 0
