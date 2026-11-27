"""Minimal client for a Lyzr Agent Studio agent (prompt 16, ADR-007).

`POST {LYZR_BASE_URL}/inference/chat/` with `x-api-key`; body `user_id`, `agent_id`, `session_id`,
`message`; reply `{"response": "..."}` (docs.lyzr.ai, "Chat With Agent (Inference v3)"). Off unless both
`LYZR_API_KEY` and `LYZR_AGENT_ID` are set. On any error, timeout or empty reply the caller gets None and the
NIM model answers instead. The key is never logged: errors are reduced to a short reason.

Not yet run against the live service (no key at the time of writing): tests use an httpx.MockTransport.
"""
from __future__ import annotations

import uuid

import httpx

# Tests swap this for an httpx.MockTransport, so no test ever calls the live API.
transport: httpx.BaseTransport | None = None
MAX_REPLY = 2000


def _cfg() -> tuple[str, str, str]:
    from app.config import get_settings

    s = get_settings()
    return s.lyzr_api_key, s.lyzr_agent_id, s.lyzr_base_url.rstrip("/") + "/inference/chat/"


def available() -> bool:
    key, agent, _ = _cfg()
    return bool(key and agent)


def chat(message: str, *, user_ref: str, timeout: float = 6.0) -> tuple[str | None, str]:
    """(reply, reason). reason is "ok", "not_configured", "timeout", "http_<status>" or "error"."""
    key, agent, url = _cfg()
    if not key or not agent:
        return None, "not_configured"
    # A fresh session per question: the grounding is rebuilt from the database every time, so Lyzr never
    # answers from a stale copy of the request.
    body = {"user_id": user_ref, "agent_id": agent, "session_id": f"{agent}-{uuid.uuid4().hex[:12]}",
            "message": message}
    try:
        with httpx.Client(transport=transport, timeout=timeout) as client:
            r = client.post(url, json=body, headers={"x-api-key": key, "Content-Type": "application/json"})
    except httpx.TimeoutException:
        return None, "timeout"
    except Exception:
        return None, "error"
    if r.status_code != 200:
        return None, f"http_{r.status_code}"
    try:
        text = r.json().get("response")
    except Exception:
        return None, "error"
    if not isinstance(text, str) or not text.strip():
        return None, "empty"
    return text.strip()[:MAX_REPLY], "ok"
