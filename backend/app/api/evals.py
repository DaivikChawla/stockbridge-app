"""The committed eval results for the dashboard's Impact and evals page (prompt 29).

Read-only. Serves `backend/evals/results/evals.json` exactly as `python -m evals.report` wrote it: nothing is re-run
and no figure is typed by hand (AGENTS.md §5). Every metric carries its own label, unit, source and N.
"""
from __future__ import annotations

import json
from functools import lru_cache
from pathlib import Path
from typing import Literal

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field

from app.authz import OFFICE, Principal, principal
from app.errors import forbidden, responses

router = APIRouter(prefix="/v1", tags=["evals"])

RESULTS = Path(__file__).resolve().parents[2] / "evals" / "results" / "evals.json"

Source = Literal["synthetic", "team_script_text", "measured_team_clips"]


class EvalMetric(BaseModel):
    key: str
    label: str = Field(description="What was measured, in the eval's own words")
    value: float | None = Field(description="Null when the eval could not measure it")
    unit: Literal["bills", "ratio", "ms", "INR", "percent", "units", "requests", "taps"]
    source: Source
    n: int | None = Field(None, description="How many cases (lines, conversations, seeds, clips) it was measured on")


class EvalSection(BaseModel):
    id: str
    status: Literal["measured", "pending"]
    label: str
    metrics: list[EvalMetric]


class EvalsOut(BaseModel):
    generated_at: str
    git_sha: str
    sources: dict[Source, str]
    sections: list[EvalSection]


@lru_cache(maxsize=1)
def load_evals(path: Path = RESULTS) -> EvalsOut:
    return EvalsOut.model_validate(json.loads(path.read_text(encoding="utf-8")))


@router.get("/evals", response_model=EvalsOut, operation_id="get_evals", responses=responses(401, 403))
async def get_evals(p: Principal = Depends(principal)) -> EvalsOut:
    """The measured results, as committed. Office only."""
    if p.role not in OFFICE:
        raise forbidden("Only the office reads the eval results.")
    return load_evals()
