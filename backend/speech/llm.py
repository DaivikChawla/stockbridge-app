"""Minimal client for NVIDIA NIM's OpenAI-compatible chat API.

Key, model and base URL come from settings (`NVIDIA_API_KEY`, `STOCKBRIDGE_MODEL`, `NIM_BASE_URL`; the default
model is set in app/config.py, chosen by measured parse latency, see the p14 PR). With no key, or on
any error or timeout, callers get None and fall back to the rule-based path, so the demo never breaks because a
free API is slow or down.

With `schema`, the request asks for constrained JSON (`response_format` json_schema), so the model can only
answer with item ids from the shop's catalogue. The caller still validates everything it gets.
"""
from __future__ import annotations

import json
import re

import httpx

# Tests swap this for an httpx.MockTransport, so no test ever calls the live API.
transport: httpx.BaseTransport | None = None


def _cfg() -> tuple[str, str, str]:
    from app.config import get_settings

    s = get_settings()
    return s.nvidia_api_key, s.stockbridge_model, s.nim_base_url.rstrip("/") + "/chat/completions"


def available() -> bool:
    key, model, _ = _cfg()
    return bool(key and model)


def chat_json(system: str, user: str, *, timeout: float = 12.0, model: str | None = None,
              schema: dict | None = None) -> dict | None:
    """Ask the model for a JSON object. Returns the parsed dict, or None on any failure."""
    key, default_model, url = _cfg()
    if not key or not (model or default_model):
        return None
    body: dict = {
        "model": model or default_model,
        "temperature": 0,
        "max_tokens": 400,
        "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
    }
    if schema is not None:
        body["response_format"] = {"type": "json_schema", "json_schema": {"name": "bill", "schema": schema}}
    try:
        with httpx.Client(transport=transport, timeout=timeout) as client:
            r = client.post(url, json=body, headers={"Authorization": f"Bearer {key}"})
        r.raise_for_status()
        text = r.json()["choices"][0]["message"]["content"] or ""
    except Exception:
        return None
    m = re.search(r"\{.*\}", text, flags=re.S)
    if not m:
        return None
    try:
        data = json.loads(m.group(0))
    except json.JSONDecodeError:
        return None
    return data if isinstance(data, dict) else None


def chat_text(system: str, user: str, *, timeout: float = 8.0, max_tokens: int = 220) -> str | None:
    """Ask the model for a short plain-text answer (the owner messaging fallback). None on any failure."""
    key, model, url = _cfg()
    if not key or not model:
        return None
    body = {"model": model, "temperature": 0.2, "max_tokens": max_tokens,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}]}
    try:
        with httpx.Client(transport=transport, timeout=timeout) as client:
            r = client.post(url, json=body, headers={"Authorization": f"Bearer {key}"})
        r.raise_for_status()
        text = r.json()["choices"][0]["message"]["content"] or ""
    except Exception:
        return None
    # Some models think aloud in <think> tags before answering; the owner only gets the answer.
    text = re.sub(r"<think>.*?</think>", "", text, flags=re.S).strip()
    return text or None
