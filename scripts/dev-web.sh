#!/usr/bin/env bash
# Run the Next.js dashboard on http://localhost:3000.
set -euo pipefail
cd "$(dirname "$0")/../web"
pnpm install
exec pnpm dev
