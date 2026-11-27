"""Voice replies: Sarvam Bulbul text to speech, cached per message (prompt 16).

`POST https://api.sarvam.ai/text-to-speech` (`api-subscription-key`; body `text`, `language_code`, `speaker`,
`model`) returns `{"audios": [base64 wav]}`. The cache holds audio of *our own* messages only, never anything a
user said: one file per (model, speaker, locale, text), so a message is synthesised once however often the
owner taps Listen. Concurrent misses for the same message share one call (Sarvam credits are limited).

No key → `TtsUnavailable`, and the apps hide Listen. Errors never include the key: only the status code.
"""
from __future__ import annotations

import asyncio
import base64
import hashlib
import logging
import os
import tempfile
from pathlib import Path

import httpx

log = logging.getLogger("stockbridge.tts")

# Tests swap this for an httpx.MockTransport, so no test ever calls the live API.
transport: httpx.BaseTransport | None = None
LANG = {"en": "en-IN", "hi": "hi-IN", "pa": "pa-IN"}
MAX_CHARS = 500
_locks: dict[str, asyncio.Lock] = {}


class TtsUnavailable(Exception):
    def __init__(self, reason: str):
        super().__init__(reason)
        self.reason = reason


def _settings():
    from app.config import get_settings

    return get_settings()


def available() -> bool:
    return bool(_settings().sarvam_api_key)


def cache_key(model: str, speaker: str, locale: str, text: str) -> str:
    return hashlib.sha256("\x00".join((model, speaker, locale, text)).encode("utf-8")).hexdigest()


def cache_path(key: str) -> Path:
    return Path(_settings().tts_cache_dir) / f"{key}.wav"


def synthesize(text: str, locale: str, *, timeout: float = 15.0) -> bytes:
    """One live call. Raises TtsUnavailable."""
    s = _settings()
    if not s.sarvam_api_key:
        raise TtsUnavailable("not_configured")
    body = {"text": text[:MAX_CHARS], "language_code": LANG.get(locale, "en-IN"), "speaker": s.sarvam_tts_speaker,
            "model": s.sarvam_tts_model}
    try:
        with httpx.Client(transport=transport, timeout=timeout) as client:
            r = client.post(s.sarvam_tts_url, json=body, headers={"api-subscription-key": s.sarvam_api_key})
    except httpx.TimeoutException:
        raise TtsUnavailable("timeout") from None
    except Exception:
        raise TtsUnavailable("error") from None
    if r.status_code != 200:
        log.warning("tts.failed status=%s", r.status_code)
        raise TtsUnavailable(f"http_{r.status_code}")
    try:
        audios = r.json()["audios"]
        audio = base64.b64decode(audios[0]) if len(audios) == 1 else _join_wavs([base64.b64decode(a) for a in audios])
    except Exception:
        raise TtsUnavailable("bad_response") from None
    if not audio:
        raise TtsUnavailable("empty")
    return audio


def _join_wavs(parts: list[bytes]) -> bytes:
    """Several WAV chunks → one WAV (same format): first header, all data."""
    import io
    import wave

    out = io.BytesIO()
    with wave.open(io.BytesIO(parts[0])) as first:
        params = first.getparams()
    with wave.open(out, "wb") as w:
        w.setparams(params)
        for p in parts:
            with wave.open(io.BytesIO(p)) as r:
                w.writeframes(r.readframes(r.getnframes()))
    return out.getvalue()


def _write_atomic(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp = tempfile.mkstemp(dir=path.parent, suffix=".part")
    with os.fdopen(fd, "wb") as f:
        f.write(data)
    os.replace(tmp, path)


async def speak(text: str, locale: str) -> tuple[bytes, bool]:
    """(wav bytes, from_cache). One live call per distinct message, even under concurrent taps."""
    s = _settings()
    text = text[:MAX_CHARS]  # the key hashes exactly what is spoken
    key = cache_key(s.sarvam_tts_model, s.sarvam_tts_speaker, locale, text)
    path = cache_path(key)
    if await asyncio.to_thread(path.exists):
        return await asyncio.to_thread(path.read_bytes), True
    if not s.sarvam_api_key:
        raise TtsUnavailable("not_configured")
    lock = _locks.setdefault(key, asyncio.Lock())
    try:
        async with lock:
            if await asyncio.to_thread(path.exists):
                return await asyncio.to_thread(path.read_bytes), True
            audio = await asyncio.to_thread(synthesize, text, locale)
            await asyncio.to_thread(_write_atomic, path, audio)
    finally:
        if not lock.locked():
            _locks.pop(key, None)
    return audio, False
