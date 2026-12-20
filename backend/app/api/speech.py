"""Speech proxy for Auto mode: `WS /v1/ws/speech/{shop_id}` (ARCHITECTURE §2, §8.3, §10 a).

Protocol:
1. Client: `{"type": "auth", "token": "…", "locale": "hi" | "en"}` as the first message (within 10 s).
   Any other locale (an old app may still send "pa") is read as "hi".
   The server checks the user (the shop's owner or counter helper) and a live `microphone` consent.
   Refusals close with 4401 (token), 4403 (role or consent), 4404 (shop).
2. Server: `{"type": "ready", "stt": "sarvam" | "device"}`. `device` means: send on-device text instead.
3. Client: binary frames of 16 kHz, 16-bit mono PCM (after on-device VAD), or
   `{"type": "text", "text": "…", "utterance_id": "…"}` (the on-device path on the same socket), or
   `{"type": "flush"}` / `{"type": "end"}`.
4. Server: `transcript.partial {text}`, `transcript.final {text, utterance_id}`, `items.parsed {counter, sale,
   parser, timings_ms}`, `fallback {to: "device", reason}`, `error {code}`. With SARVAM_DIARIZATION on, a final
   that Sarvam heard in two voices comes as one `transcript.final` per voice (`utterance_id` ending `-s0`, `-s1`).
   SARVAM_BATCH_SPLIT_ENABLED does the same through Sarvam's Batch API (p108): an utterance of 2 s or more waits
   up to 10 s for speaker labels, and on any error or delay it stays one utterance.

If Sarvam can't be reached or fails mid-stream, the socket stays open, sends `fallback`, and an `agent.step`
event records the recovery on the dashboard trace. Text messages keep working.

**Audio is never stored**: frames go from this socket to Sarvam in memory and are dropped. Nothing writes audio
to disk, the database or logs; transcripts are not logged.
With the batch split on, one utterance's audio is held in memory until its final, sent to Sarvam, then dropped.
"""
from __future__ import annotations

import asyncio
import contextlib
import json
import time
import uuid
from typing import Any

from fastapi import APIRouter, WebSocket, WebSocketDisconnect

from app import capture_flow as cf
from app.api.counter import add_heard, counter_shop, replace_heard
from app.authz import load_principal
from app.config import get_settings
from app.db import sessionmaker
from app.errors import ApiError
from app.models.base import utcnow
from speech import keyterms
from speech.sarvam import LANGS as SPEECH_LOCALES
from speech.sarvam import SarvamError, SarvamStream

router = APIRouter(tags=["speech"])

CLOSE = {401: 4401, 403: 4403, 404: 4404}
RECHECK_S = 10.0  # while audio flows, consent and access are re-checked this often
# The phone sends audio only while someone speaks, and Sarvam ends a session after 60 s with no audio. Without a ping
# in a quiet spell, the first lull at the counter dropped every shop to the phone's recogniser for good.
KEEPALIVE_S = 20.0
# Tests replace this with a fake that speaks Sarvam's protocol.
stream_factory: Any = SarvamStream
batch_splitter: Any = None  # p108: tests swap this; None means speech.sarvam_batch.split_speakers
SPLIT_TIMEOUT_S = 10.0  # p110: hard cap on background speaker split; fail-safe keeps the single utterance
# p108: only utterances this long go to the Batch API, so a short single order is never held back.
MIN_SPLIT_BYTES = 2 * 16000 * 2  # 2 s of 16 kHz 16-bit mono
MAX_SPLIT_BYTES = 30 * 16000 * 2  # keep at most the last 30 s in memory


async def _check(token: str, shop_id: uuid.UUID) -> tuple[uuid.UUID, uuid.UUID, list[str]]:
    """User, consent and keyterms in a short session of its own (sockets never hold a pooled connection)."""
    async with sessionmaker()() as session:
        p = await load_principal(session, token)
        shop = await counter_shop(p, shop_id)
        await cf.require_consent(session, shop.id, "microphone")
        terms = await keyterms.for_shop(session, p.distributor_id, shop.id, utcnow().date())
        return p.distributor_id, shop.id, terms


async def _split(audio: bytes, api_key: str, locale: str) -> list[str] | None:
    """p108/p110: speaker texts from Sarvam's Batch API, or None (keep one utterance). Never raises."""
    try:
        from speech.sarvam_batch import split_speakers

        splitter = batch_splitter or split_speakers
        return await asyncio.wait_for(
            splitter(audio, api_key=api_key, language="en-IN" if locale == "en" else "hi-IN"),
            timeout=SPLIT_TIMEOUT_S,
        )
    except Exception:  # noqa: BLE001  fail-safe: the bill stays as one
        return None


async def _heard(ws: WebSocket, token: str, shop_id: uuid.UUID, text: str, utterance_id: str,
                 stt_ms: int | None) -> dict[str, Any]:
    async with sessionmaker()() as session:
        p = await load_principal(session, token)  # role, scope and consent re-checked on every final
        shop = await counter_shop(p, shop_id)
        out = await add_heard(ws, p, shop, text, utterance_id, stt_ms=stt_ms)
        return {"type": "items.parsed", **out.model_dump(mode="json")}


async def _replace_heard(ws: WebSocket, token: str, shop_id: uuid.UUID, base_utterance_id: str,
                         parts: list[tuple[str, str]], stt_ms: int | None) -> dict[str, Any] | None:
    async with sessionmaker()() as session:
        p = await load_principal(session, token)
        shop = await counter_shop(p, shop_id)
        out = await replace_heard(ws, p, shop, base_utterance_id, parts, stt_ms=stt_ms)
        return {"type": "items.parsed", **out.model_dump(mode="json")} if out is not None else None


@router.websocket("/v1/ws/speech/{shop_id}")
async def ws_speech(ws: WebSocket, shop_id: uuid.UUID) -> None:
    await ws.accept()
    try:
        first = json.loads(await asyncio.wait_for(ws.receive_text(), 10))
        token = str(first["token"]) if first.get("type") == "auth" else ""
        locale = str(first.get("locale") or "hi")
        if locale not in SPEECH_LOCALES:
            locale = "hi"
        distributor_id, shop_id, terms = await _check(token, shop_id)
    except ApiError as e:
        await ws.close(CLOSE.get(e.problem.status, 4400), e.problem.code)
        return
    except (TimeoutError, KeyError, ValueError, TypeError, WebSocketDisconnect):
        with contextlib.suppress(Exception):
            await ws.close(4401, "auth_required")
        return

    send_lock = asyncio.Lock()

    async def send(msg: dict[str, Any]) -> None:
        async with send_lock:
            await ws.send_text(json.dumps(msg, ensure_ascii=False))

    async def fallback(reason: str) -> None:
        await send({"type": "fallback", "to": "device", "reason": reason})
        with contextlib.suppress(Exception):
            await cf.emit_steps(ws.app, distributor_id, shop_id,
                                lambda route: [cf.step_event(route, shop_id, "stt", "sarvam", "device", reason)])

    async def on_final(text: str, utterance_id: str, stt_ms: int | None) -> bool:
        try:
            await send({"type": "transcript.final", "text": text, "utterance_id": utterance_id})
            await send(await _heard(ws, token, shop_id, text, utterance_id, stt_ms))
        except ApiError as e:
            await send({"type": "error", "code": e.problem.code})
            if e.problem.status in (401, 403, 404):
                await ws.close(CLOSE[e.problem.status], e.problem.code)
                return False
        except (WebSocketDisconnect, RuntimeError):
            return False
        except Exception:
            # A server-side failure (database) is not a speech failure: report it, keep Sarvam.
            await send({"type": "error", "code": "server_error", "utterance_id": utterance_id})
        return True

    async def still_allowed() -> bool:
        """Consent and access, re-checked while audio flows (not only on finals), so a revoke stops it."""
        try:
            await _check(token, shop_id)
        except ApiError as e:
            with contextlib.suppress(Exception):
                await ws.close(CLOSE.get(e.problem.status, 4403), e.problem.code)
            return False
        return True

    settings = get_settings()
    stream: SarvamStream | None = None  # the live stream; None once it has failed (then: device path)
    opened: SarvamStream | None = None
    reader: asyncio.Task[None] | None = None
    keeper: asyncio.Task[None] | None = None
    split_tasks: set[asyncio.Task[None]] = set()
    last_audio = [0.0]
    heard = bytearray()  # p108: this utterance's audio, in memory only, for the speaker split; cleared per final
    last_up = [time.monotonic()]  # the last audio or ping sent to Sarvam
    checked = time.monotonic()
    if settings.sarvam_api_key:
        try:
            extra = {"diarize": True} if settings.sarvam_diarization else {}
            try:
                stream = opened = await stream_factory(settings.sarvam_api_key, settings.sarvam_ws_url,
                                                       language=locale, keyterms=terms, **extra).__aenter__()
            except SarvamError as e:
                if e.code != "diarization_refused":
                    raise
                # p71: Sarvam refused speaker labels on this socket: open it again without them.
                stream = opened = await stream_factory(settings.sarvam_api_key, settings.sarvam_ws_url,
                                                       language=locale, keyterms=terms).__aenter__()
        except SarvamError as e:
            stream = None
            await send({"type": "ready", "stt": "device"})
            await fallback(e.code)
        else:
            await send({"type": "ready", "stt": "sarvam"})

            async def split_and_replace(audio: bytes, base: str, stt_ms: int | None) -> None:
                try:
                    texts = await _split(audio, settings.sarvam_api_key, locale)
                finally:
                    del audio
                clean = [txt.strip() for txt in (texts or []) if txt.strip()]
                if len(clean) < 2:
                    return
                parts = [(f"{base}-s{k}", txt) for k, txt in enumerate(clean)]
                with contextlib.suppress(Exception):
                    msg = await _replace_heard(ws, token, shop_id, base, parts, stt_ms)
                    if msg is not None:
                        await send(msg)

            async def read() -> None:
                nonlocal stream
                try:
                    async for t in stream:  # type: ignore[union-attr]
                        if not t.final:
                            await send({"type": "transcript.partial", "text": t.text})
                        elif not t.text.strip():
                            heard.clear()  # p108: a blank final ends an utterance too
                        else:
                            stt_ms = int((time.perf_counter() - last_audio[0]) * 1000) if last_audio[0] else None
                            base = f"sv-{uuid.uuid4().hex[:20]}"
                            # p71: two voices in one final: one utterance each (the shop owner's voice is a turn too)
                            parts = ([(f"{base}-s{k}", text) for k, (_, text) in enumerate(t.turns)]
                                     if len(t.turns) > 1 else [(base, t.text)])
                            audio = bytes(heard)
                            heard.clear()  # the next utterance starts empty; this copy is dropped after split or below
                            for uid, text in parts:
                                if text.strip() and not await on_final(text, uid, stt_ms):
                                    del audio
                                    return
                            if (len(parts) == 1 and settings.sarvam_batch_split_enabled
                                    and len(audio) >= MIN_SPLIT_BYTES):
                                task = asyncio.create_task(split_and_replace(audio, base, stt_ms))
                                split_tasks.add(task)
                                task.add_done_callback(split_tasks.discard)
                            del audio
                    raise SarvamError("closed")
                except SarvamError as e:
                    stream = None
                    await fallback(e.code)
                except Exception:
                    stream = None
                    await fallback("stream_error")

            async def keepalive() -> None:
                while True:
                    await asyncio.sleep(KEEPALIVE_S / 4)
                    live = stream
                    if live is None:
                        return
                    if time.monotonic() - last_up[0] >= KEEPALIVE_S:
                        last_up[0] = time.monotonic()
                        try:
                            await live.ping()
                        except Exception:
                            return  # a broken stream: the reader reports it

            reader = asyncio.create_task(read())
            keeper = asyncio.create_task(keepalive())
    else:
        await send({"type": "ready", "stt": "device"})

    try:
        while True:
            msg = await ws.receive()
            if msg["type"] == "websocket.disconnect":
                break
            if msg.get("bytes") is not None:
                if time.monotonic() - checked > RECHECK_S:
                    checked = time.monotonic()
                    if not await still_allowed():
                        return
                if stream is not None:
                    last_audio[0] = time.perf_counter()
                    last_up[0] = time.monotonic()
                    if settings.sarvam_batch_split_enabled:  # p108: memory only, capped, cleared at each final
                        heard.extend(msg["bytes"])
                        if len(heard) > MAX_SPLIT_BYTES:
                            del heard[:len(heard) - MAX_SPLIT_BYTES]
                    try:
                        await stream.send(msg["bytes"])  # forwarded and dropped: never kept
                    except Exception:
                        stream = None  # the reader reports the failure
                continue
            try:
                data = json.loads(msg.get("text") or "")
            except json.JSONDecodeError:
                continue
            kind = data.get("type")
            if kind == "text" and str(data.get("text") or "").strip():
                uid = str(data.get("utterance_id") or f"dv-{uuid.uuid4().hex[:20]}")[:64]
                if not await on_final(str(data["text"])[:500], uid, None):
                    return
            elif kind == "flush" and stream is not None:
                with contextlib.suppress(Exception):
                    await stream.flush()
            elif kind == "end":
                break
    except WebSocketDisconnect:
        pass
    finally:
        for task in list(split_tasks):
            task.cancel()
        for task in list(split_tasks):
            with contextlib.suppress(BaseException):
                await task
        if keeper is not None:
            keeper.cancel()
        if reader is not None:
            reader.cancel()
            with contextlib.suppress(BaseException):
                await reader
        if opened is not None:
            with contextlib.suppress(Exception):
                await opened.__aexit__(None, None, None)
        with contextlib.suppress(Exception):
            await ws.close()

