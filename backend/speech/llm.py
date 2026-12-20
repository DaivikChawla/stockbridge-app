"""Minimal client for NVIDIA NIM's OpenAI-compatible chat API.

Key, model and base URL come from settings (`NVIDIA_API_KEY`, `STOCKBRIDGE_MODEL`, `NIM_BASE_URL`; the default
model is set in app/config.py, chosen in task 36 by bills saved correct at the app's deadline). With no key, or on
any error or timeout, callers get None and fall back to the rule-based path, so the demo never breaks because a
free API is slow or down.

With `schema`, the request asks for constrained JSON (`response_format` json_schema), so the model can only
answer with item ids from the shop's catalogue. The caller still validates everything it gets.
"""
from __future__ import annotations

import json
import re
import time

import httpx

# Tests swap this for an httpx.MockTransport, so no test ever calls the live API.
transport: httpx.BaseTransport | None = None


def _thinking_off() -> bool:
    from app.config import get_settings

    return get_settings().llm_thinking_off


def _post(url: str, key: str, body: dict, timeout: float) -> httpx.Response:
    """POST the chat request. With thinking off (`LLM_THINKING_OFF`, the default) the request asks the model not to
    reason first: a reasoning model otherwise spends its token budget thinking and returns empty content. A model
    that refuses the field (HTTP 400 naming it) is asked once more without it; any other error goes to the caller,
    which falls back to the rules."""
    send = {**body, "chat_template_kwargs": {"enable_thinking": False}} if _thinking_off() else body
    t0 = time.perf_counter()
    with httpx.Client(transport=transport, timeout=timeout) as client:
        r = client.post(url, json=send, headers={"Authorization": f"Bearer {key}"})
        left = timeout - (time.perf_counter() - t0)  # one deadline for both tries
        if (r.status_code == 400 and send is not body and left > 0.2
                and ("chat_template_kwargs" in r.text or "enable_thinking" in r.text)):
            r = client.post(url, json=body, headers={"Authorization": f"Bearer {key}"}, timeout=left)
    return r


def _cfg() -> tuple[str, str, str]:
    from app.config import get_settings

    s = get_settings()
    return s.nvidia_api_key, s.stockbridge_model, s.nim_base_url.rstrip("/") + "/chat/completions"


def available() -> bool:
    key, model, _ = _cfg()
    return bool(key and model)


_THINK_RE = re.compile(r"<think>.*?(?:</think>|$)", flags=re.S | re.I)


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
        r = _post(url, key, body, timeout)
        r.raise_for_status()
        text = r.json()["choices"][0]["message"]["content"] or ""
    except Exception:
        return None
    text = _THINK_RE.sub("", text).strip()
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
        r = _post(url, key, body, timeout)
        r.raise_for_status()
        text = r.json()["choices"][0]["message"]["content"] or ""
    except Exception:
        return None
    # Some models think aloud in <think> tags before answering; the owner only gets the answer.
    text = re.sub(r"<think>.*?</think>", "", text, flags=re.S).strip()
    return text or None
