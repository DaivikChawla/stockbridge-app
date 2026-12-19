"""The Sarvam streaming client against a local socket that speaks Sarvam's realtime protocol (no network)."""
from __future__ import annotations

import base64
import json
from urllib.parse import parse_qs, urlparse

import pytest
from websockets.asyncio.server import serve
from websockets.datastructures import Headers
from websockets.exceptions import InvalidStatus
from websockets.http11 import Response

from speech import sarvam
from speech.sarvam import MAX_FRAME, SarvamError, SarvamStream


async def _server(handler):
    srv = await serve(handler, "127.0.0.1", 0)
    port = srv.sockets[0].getsockname()[1]
    return srv, f"ws://127.0.0.1:{port}/speech-to-text-realtime/ws"


async def test_sends_pcm_frames_and_reads_partial_and_final():
    seen: dict = {"frames": []}

    async def handler(ws):
        req = ws.request
        seen["key"] = req.headers.get("api-subscription-key")
        seen["query"] = parse_qs(urlparse(req.path).query)
        await ws.send(json.dumps({"type": "session.begin"}))
        async for raw in ws:
            msg = json.loads(raw)
            if msg.get("event") == "audio_input":
                seen["frames"].append(len(base64.b64decode(msg["audio"])))
                if len(seen["frames"]) == 3:
                    await ws.send(json.dumps({"type": "transcript.partial", "text": "भैया"}))
                    await ws.send(json.dumps({"type": "transcript.final", "text": "भैया दो maggi"}))
                    await ws.send(json.dumps({"type": "session.end", "audio_duration_s": 1.0}))
            elif msg.get("event") == "end":
                return

    srv, url = await _server(handler)
    async with srv:
        async with SarvamStream("k-123", url, language="en", keyterms=["Parle-G", "मैगी"]) as s:
            await s.send(b"\x00" * (MAX_FRAME * 2 + 10))  # split into three frames, none over 500 ms
            got = [(t.final, t.text) async for t in s]
    assert got == [(False, "भैया"), (True, "भैया दो maggi")]
    assert seen["frames"] == [MAX_FRAME, MAX_FRAME, 10]
    assert seen["key"] == "k-123"
    q = seen["query"]
    assert q["model"] == ["saaras:v4"] and q["mode"] == ["codemix"] and q["language_code"] == ["en-IN"]
    assert q["sample_rate"] == ["16000"] and json.loads(q["keyterms"][0]) == ["Parle-G", "मैगी"]


async def test_fatal_error_raises_and_bad_handshake_is_connect_failed():
    async def handler(ws):
        await ws.send(json.dumps({"type": "error", "code": "invalid_subscription_key", "is_fatal": True}))

    srv, url = await _server(handler)
    async with srv:
        async with SarvamStream("bad", url) as s:
            with pytest.raises(SarvamError) as e:
                async for _ in s:
                    pass
    assert e.value.code == "invalid_subscription_key"
    with pytest.raises(SarvamError) as e:
        async with SarvamStream("k", "ws://127.0.0.1:9/none", open_timeout=1):
            pass
    assert e.value.code == "connect_failed"


async def test_diarization_asks_for_speaker_labels_and_groups_words_into_turns():
    seen: dict = {}

    async def handler(ws):
        seen["query"] = parse_qs(urlparse(ws.request.path).query)
        await ws.send(json.dumps({"type": "session.begin"}))
        async for raw in ws:
            if json.loads(raw).get("event") == "audio_input":
                words = [{"word": "do", "speaker": "0"}, {"word": "lays", "speaker": "0"},
                         {"word": "ek", "speaker": "1"}, {"word": "kurkure", "speaker": "1"}]
                await ws.send(json.dumps({"type": "transcript.final", "text": "do lays ek kurkure", "words": words}))
                await ws.send(json.dumps({"type": "transcript.final", "text": "ek maggi",
                                          "words": [{"word": "ek"}, {"word": "maggi"}]}))
                await ws.send(json.dumps({"type": "session.end"}))
            else:
                return

    srv, url = await _server(handler)
    async with srv:
        async with SarvamStream("k", url, diarize=True) as s:
            await s.send(b"\x00" * 10)
            got = [t async for t in s]
    assert seen["query"]["with_diarization"] == ["true"] and seen["query"]["timestamp_granularity"] == ["word"]
    assert got[0].turns == [("0", "do lays"), ("1", "ek kurkure")]
    assert got[1].turns == []  # no labels: one utterance, as without diarization


def test_diarization_is_off_unless_asked():
    from speech.sarvam import stream_url
    assert "with_diarization" not in stream_url("wss://x/ws")


@pytest.mark.parametrize(("status", "diarize", "code"), [
    (400, True, "diarization_refused"),
    (422, True, "diarization_refused"),
    (400, False, "connect_failed"),
    (401, True, "connect_failed"),
    (403, True, "connect_failed"),
    (429, True, "connect_failed"),
])
async def test_speaker_parameter_handshake_refusal_can_retry_without_labels(monkeypatch, status, diarize, code):
    async def refused(*args, **kwargs):
        raise InvalidStatus(Response(status, "Rejected", Headers()))

    monkeypatch.setattr(sarvam, "connect", refused)
    with pytest.raises(SarvamError) as err:
        async with SarvamStream("test", "wss://speech.invalid/ws", diarize=diarize):
            pass
    assert err.value.code == code


async def test_a_refused_diarization_parameter_is_raised_on_open():
    async def handler(ws):
        await ws.send(json.dumps({"type": "error", "code": "invalid_request", "is_fatal": True}))

    srv, url = await _server(handler)
    async with srv:
        with pytest.raises(SarvamError) as e:
            async with SarvamStream("k", url, diarize=True):
                pass
    assert e.value.code == "diarization_refused"
