"""Disk cache for live model calls made by the evals, so a re-run costs nothing.

Lives in `backend/.cache/evals/` (git-ignored). Keys are sha256 of everything that changes the answer (model,
prompt, input, config). Only successful answers are stored; a failure is retried on the next run.
Entries hold the answer and the latency measured when it was first fetched.
"""
from __future__ import annotations

import hashlib
import json
import time
from collections.abc import Callable
from pathlib import Path
from typing import Any

from app.config import BACKEND

DIR = BACKEND / ".cache" / "evals"


def key(*parts: Any) -> str:
    h = hashlib.sha256()
    for p in parts:
        h.update(json.dumps(p, sort_keys=True, ensure_ascii=False, default=str).encode())
        h.update(b"\x00")
    return h.hexdigest()


class Store:
    """A JSON-lines file of {"k", "v", "ms"}. Loaded once, appended to on each new answer."""

    def __init__(self, name: str, directory: Path | None = None) -> None:
        self.path = (directory or DIR) / f"{name}.jsonl"
        self.data: dict[str, dict] = {}
        self.hits = self.misses = 0
        self.failed: set[str] = set()  # keys whose call failed in this run (failures are never written to disk)
        if self.path.exists():
            for line in self.path.read_text(encoding="utf-8").splitlines():
                try:
                    row = json.loads(line)
                    self.data[row["k"]] = row
                except (json.JSONDecodeError, KeyError):
                    continue

    def get(self, k: str) -> dict | None:
        return self.data.get(k)

    def put(self, k: str, v: Any, ms: float) -> None:
        row = {"k": k, "v": v, "ms": round(ms, 1)}
        self.data[k] = row
        self.path.parent.mkdir(parents=True, exist_ok=True)
        with self.path.open("a", encoding="utf-8") as f:
            f.write(json.dumps(row, ensure_ascii=False) + "\n")

    def fetch(self, k: str, call: Callable[[], Any]) -> tuple[Any, float, bool]:
        """(answer, latency ms when first fetched, from cache?). None answers are not stored."""
        hit = self.get(k)
        if hit is not None:
            self.hits += 1
            return hit["v"], hit["ms"], True
        self.misses += 1
        t = time.perf_counter()
        v = call()
        ms = (time.perf_counter() - t) * 1000
        if v is not None:
            self.put(k, v, ms)
        return v, ms, False


def percentile(xs: list[float], p: float) -> float | None:
    """Nearest-rank percentile (p in 0-100). None for an empty list."""
    if not xs:
        return None
    s = sorted(xs)
    k = max(0, min(len(s) - 1, -(-len(s) * p // 100) - 1))
    return round(s[int(k)], 1)
