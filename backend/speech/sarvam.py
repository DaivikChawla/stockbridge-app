"""Sarvam Saaras v4 streaming speech-to-text, server side (ARCHITECTURE §2, §8.3).

The phone streams 16 kHz, 16-bit mono PCM to our proxy (`/v1/ws/speech/{shop_id}`); the proxy forwards it here
and gets partial and final transcripts back. Endpoint: Sarvam's realtime WebSocket, `mode=codemix` (Hindi words
in Devanagari, English words in Latin script), VAD endpointing, and up to 50 keyterms from the distributor's catalogue.

**Audio is never stored.** Each frame is base64-encoded in memory, sent, and dropped. Nothing here writes audio
to disk, the database or logs, and transcripts are not logged either.
"""
from __future__ import annotations

import base64
import json
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Any
from urllib.parse import urlencode

from websockets.asyncio.client import ClientConnection, connect

MAX_FRAME = 16000  # bytes: 500 ms of 16 kHz 16-bit mono, Sarvam's largest frame
LANGS = {"hi": "hi-IN", "en": "en-IN"}


class SarvamError(Exception):
    def __init__(self, code: str, message: str = "") -> None:
        super().__init__(f"{code}: {message}")
        self.code = code


@dataclass
class Transcript:
    final: bool
    text: str


def stream_url(base: str, *, language: str = "hi", keyterms: list[str] | None = None) -> str:
    q: dict[str, Any] = {"language_code": LANGS.get(language, "hi-IN"), "model": "saaras:v4", "mode": "codemix",
                         "sample_rate": 16000, "encoding": "linear16", "endpointing": "vad"}
    if keyterms:
        q["keyterms"] = json.dumps(keyterms[:50], ensure_ascii=False)
    return f"{base}?{urlencode(q)}"


class SarvamStream:
    """One streaming session. `async with SarvamStream(...) as s: await s.send(pcm); async for t in s: ...`"""

    def __init__(self, api_key: str, base_url: str, *, language: str = "hi", keyterms: list[str] | None = None,
                 open_timeout: float = 5.0) -> None:
        self._url = stream_url(base_url, language=language, keyterms=keyterms)
        self._key = api_key
        self._timeout = open_timeout
        self._ws: ClientConnection | None = None

    async def __aenter__(self) -> SarvamStream:
        try:
            self._ws = await connect(self._url, additional_headers={"api-subscription-key": self._key},
                                     open_timeout=self._timeout, max_size=2**20)
        except Exception as e:  # handshake refused (bad key: 403), DNS, timeout
            raise SarvamError("connect_failed", type(e).__name__) from None
        return self

    async def __aexit__(self, *_: object) -> None:
        if self._ws is not None:
            try:
                await self._ws.send(json.dumps({"event": "end"}))
            except Exception:
                pass
            await self._ws.close()

    async def send(self, pcm: bytes) -> None:
        assert self._ws is not None
        for i in range(0, len(pcm), MAX_FRAME):
            chunk = pcm[i:i + MAX_FRAME]
            await self._ws.send(json.dumps({"event": "audio_input", "audio": base64.b64encode(chunk).decode()}))

    async def flush(self) -> None:
        """Finalise what was said so far without waiting for the silence detector."""
        assert self._ws is not None
        await self._ws.send(json.dumps({"event": "flush"}))

    async def ping(self) -> None:
        """Keep the session open while nobody speaks: Sarvam ends a session after 60 s with no audio or ping."""
        assert self._ws is not None
        await self._ws.send(json.dumps({"event": "ping"}))

    def __aiter__(self) -> AsyncIterator[Transcript]:
        return self._read()

    async def _read(self) -> AsyncIterator[Transcript]:
        assert self._ws is not None
        async for raw in self._ws:
            if isinstance(raw, bytes):
                continue
            try:
                msg = json.loads(raw)
            except json.JSONDecodeError:
                continue
            kind = msg.get("type") or msg.get("event") or ""
            data = msg.get("data") if isinstance(msg.get("data"), dict) else msg
            if kind == "transcript.partial":
                yield Transcript(False, str(data.get("text", "")))
            elif kind == "transcript.final":
                yield Transcript(True, str(data.get("text", "")))
            elif kind == "error":
                if data.get("is_fatal", True):
                    raise SarvamError(str(data.get("code", "error")), str(data.get("message", ""))[:200])
            elif kind == "session.end":
                return
