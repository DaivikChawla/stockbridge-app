"""Sarvam Saaras v4 streaming speech-to-text, server side (ARCHITECTURE §2, §8.3).

The phone streams 16 kHz, 16-bit mono PCM to our proxy (`/v1/ws/speech/{shop_id}`); the proxy forwards it here
and gets partial and final transcripts back. Endpoint: Sarvam's realtime WebSocket, `mode=codemix` (Hindi words
in Devanagari, English words in Latin script), VAD endpointing, and up to 50 keyterms from the shop's catalogue.

**Audio is never stored.** Each frame is base64-encoded in memory, sent, and dropped. Nothing here writes audio
to disk, the database or logs, and transcripts are not logged either.
"""
from __future__ import annotations

import asyncio
import base64
import json
from collections.abc import AsyncIterator
from dataclasses import dataclass, field
from typing import Any
from urllib.parse import urlencode

from websockets.asyncio.client import ClientConnection, connect
from websockets.exceptions import InvalidStatus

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
    # p71: with diarization on, a final's words grouped into turns by speaker, in order: (speaker, text). Empty when
    # Sarvam gave no speaker labels; then the final is one utterance, as before.
    turns: list[tuple[str, str]] = field(default_factory=list)


def speaker_turns(words: Any) -> list[tuple[str, str]]:
    """Consecutive words of one speaker as one turn. Words without a speaker label make no turns at all."""
    if not isinstance(words, list) or not words:
        return []
    turns: list[tuple[str, str]] = []
    for w in words:
        if not isinstance(w, dict) or w.get("speaker") is None:
            return []
        spk, word = str(w["speaker"]), str(w.get("word") or w.get("text") or "").strip()
        if not word:
            continue
        if turns and turns[-1][0] == spk:
            turns[-1] = (spk, f"{turns[-1][1]} {word}")
        else:
            turns.append((spk, word))
    return turns


def stream_url(base: str, *, language: str = "hi", keyterms: list[str] | None = None, diarize: bool = False) -> str:
    q: dict[str, Any] = {"language_code": LANGS.get(language, "hi-IN"), "model": "saaras:v4", "mode": "codemix",
                         "sample_rate": 16000, "encoding": "linear16", "endpointing": "vad"}
    if keyterms:
        q["keyterms"] = json.dumps(keyterms[:50], ensure_ascii=False)
    if diarize:  # p71: speaker labels on each final's words (Sarvam realtime `with_diarization`)
        # Word times are a documented realtime parameter; with diarization the words carry `speaker` too. If Sarvam
        # ignores `with_diarization`, the words come without speakers and nothing changes.
        q["timestamp_granularity"] = "word"
        q["with_diarization"] = "true"
    return f"{base}?{urlencode(q)}"


class SarvamStream:
    """One streaming session. `async with SarvamStream(...) as s: await s.send(pcm); async for t in s: ...`"""

    def __init__(self, api_key: str, base_url: str, *, language: str = "hi", keyterms: list[str] | None = None,
                 open_timeout: float = 5.0, diarize: bool = False) -> None:
        self._url = stream_url(base_url, language=language, keyterms=keyterms, diarize=diarize)
        self._diarize = diarize
        self._key = api_key
        self._timeout = open_timeout
        self._ws: ClientConnection | None = None

    async def __aenter__(self) -> SarvamStream:
        try:
            self._ws = await connect(self._url, additional_headers={"api-subscription-key": self._key},
                                     open_timeout=self._timeout, max_size=2**20)
        except InvalidStatus as e:
            status = e.response.status_code
            code = "diarization_refused" if self._diarize and status in (400, 422) else "connect_failed"
            raise SarvamError(code, f"HTTP {status}") from None
        except Exception as e:  # handshake refused (bad key: 403), DNS, timeout
            raise SarvamError("connect_failed", type(e).__name__) from None
        if self._diarize:
            await self._first_reply()
        return self

    async def _first_reply(self) -> None:
        """p71: with diarization, read Sarvam's first message: a refused parameter is a fatal `error` right after the
        handshake, raised here so the caller can open again without it. `session.begin` is the normal answer."""
        assert self._ws is not None
        try:
            raw = await asyncio.wait_for(self._ws.recv(), self._timeout)
        except Exception:
            return  # nothing yet: carry on, as without diarization
        try:
            msg = json.loads(raw)
        except (json.JSONDecodeError, TypeError):
            return
        data = msg.get("data") if isinstance(msg.get("data"), dict) else msg
        if (msg.get("type") or msg.get("event")) == "error" and data.get("is_fatal", True):
            await self._ws.close()
            raise SarvamError("diarization_refused", str(data.get("code", "error")))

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
                yield Transcript(True, str(data.get("text", "")), speaker_turns(data.get("words")))
            elif kind == "error":
                if data.get("is_fatal", True):
                    raise SarvamError(str(data.get("code", "error")), str(data.get("message", ""))[:200])
            elif kind == "session.end":
                return
