#!/usr/bin/env bash
# Run the backend with the demo UI on http://localhost:8000 (auto-reload).
# Loads the optional root .env (NVIDIA_API_KEY etc.) before moving into backend/.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
if [ -f .env ]; then
  set -a; . ./.env; set +a
fi
cd backend
uv sync
exec uv run uvicorn app.main:app --reload --port "${PORT:-8000}"
