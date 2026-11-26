"""Write the OpenAPI contract: `uv run python -m app.contract openapi.json` (scripts/gen-api-clients.sh)."""
from __future__ import annotations

import json
import sys
from pathlib import Path


def main(dest: str) -> None:
    from app.main import app

    Path(dest).write_text(json.dumps(app.openapi(), indent=2, ensure_ascii=False, sort_keys=False) + "\n",
                          encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "openapi.json")
