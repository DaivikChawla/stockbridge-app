#!/usr/bin/env bash
# Generate the API contract and its clients. Run after any API change, and commit the results.
#   backend/openapi.json                       from the FastAPI app (the single contract)
#   web/src/lib/api/schema.d.ts                openapi-typescript
#   android/core/model/.../api/ApiModels.kt    kotlinx.serialization models (scripts/gen_kotlin_models.py)
# CI runs this with --check and fails if any generated file is stale.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
check=false
[ "${1:-}" = "--check" ] && check=true

kt_out="$root/android/core/model/src/main/kotlin/com/teamterra/stockbridge/core/model/api/ApiModels.kt"
ts_out="$root/web/src/lib/api/schema.d.ts"

(cd "$root/backend" && uv run python -m app.contract "$root/backend/openapi.json")
python3 "$root/scripts/gen_kotlin_models.py" "$root/backend/openapi.json" "$kt_out"
if [ -d "$root/web/node_modules" ] || [ "$check" = false ]; then
  (cd "$root/web" && pnpm exec openapi-typescript "$root/backend/openapi.json" -o "$ts_out" >/dev/null)
fi

if [ "$check" = true ]; then
  if ! git -C "$root" diff --exit-code -- backend/openapi.json "$kt_out" "$ts_out"; then
    echo "Generated API files are stale: run scripts/gen-api-clients.sh and commit." >&2
    exit 1
  fi
fi
echo "API contract and clients are up to date."
