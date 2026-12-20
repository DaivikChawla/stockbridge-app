"""p108: the Batch API speaker split is fail-safe: two speakers split, anything else keeps one utterance."""
from __future__ import annotations

import asyncio

import httpx
import pytest

from speech import sarvam_batch as B

PCM = b"\x00\x01" * 16000  # 1 s


def _sarvam(entries, *, state="Completed", fail_at: str | None = None, slow_s: float = 0.0):
    seen: list[str] = []

    async def handler(req: httpx.Request) -> httpx.Response:
        path = req.url.path
        seen.append(f"{req.method} {path}")
        if slow_s:
            await asyncio.sleep(slow_s)
        if fail_at and fail_at in path:
            return httpx.Response(500, json={"error": {"message": "boom"}})
        if req.method == "POST" and path.endswith("/job/v1"):
            assert req.headers["api-subscription-key"] == "k"
            body = __import__("json").loads(req.content)["job_parameters"]
            assert body["with_diarization"] is True and body["num_speakers"] == 2 and body["model"] == "saaras:v4"
            return httpx.Response(202, json={"job_id": "j1", "job_state": "Accepted"})
        if path.endswith("/upload-files"):
            return httpx.Response(200, json={"upload_urls": {"utterance.wav": {"file_url": "https://store.test/up"}}})
        if req.method == "PUT":
            assert req.content[:4] == b"RIFF"  # a WAV built in memory
            return httpx.Response(200)
        if path.endswith("/start"):
            return httpx.Response(200, json={"job_state": "Pending"})
        if path.endswith("/status"):
            return httpx.Response(200, json={"job_state": state, "job_details": [
                {"state": "Success", "outputs": [{"file_name": "0.json"}]}]})
        if path.endswith("/download-files"):
            return httpx.Response(200, json={"download_urls": {"0.json": {"file_url": "https://store.test/out"}}})
        if path == "/out":
            return httpx.Response(200, json={"diarized_transcript": {"entries": entries}})
        return httpx.Response(404)

    return handler, seen


@pytest.fixture
def sarvam(monkeypatch):
    def install(*a, **kw):
        handler, seen = _sarvam(*a, **kw)
        monkeypatch.setattr(B, "transport", httpx.MockTransport(handler))
        return seen
    return install


TWO = [{"speaker_id": "0", "transcript": "ek lays ek kurkure"}, {"speaker_id": "1", "transcript": "ek parle g"},
       {"speaker_id": "0", "transcript": "bas"}]


async def test_two_speakers_come_back_as_one_text_each_in_speaking_order(sarvam):
    seen = sarvam(TWO)
    assert await B.split_speakers(PCM, api_key="k") == ["ek lays ek kurkure bas", "ek parle g"]
    assert seen[0] == "POST /speech-to-text/job/v1" and seen[-1] == "GET /out"


async def test_one_speaker_keeps_the_utterance_whole(sarvam):
    sarvam([{"speaker_id": "0", "transcript": "ek lays"}, {"speaker_id": "0", "transcript": "ek kurkure"}])
    assert await B.split_speakers(PCM, api_key="k") is None


@pytest.mark.parametrize("fail_at", ["/job/v1", "/upload-files", "/start", "/download-files"])
async def test_any_sarvam_error_keeps_the_utterance_whole(sarvam, fail_at):
    sarvam(TWO, fail_at=fail_at)
    assert await B.split_speakers(PCM, api_key="k") is None


async def test_a_failed_job_keeps_the_utterance_whole(sarvam):
    sarvam(TWO, state="Failed")
    assert await B.split_speakers(PCM, api_key="k") is None


async def test_a_slow_sarvam_is_cut_off_at_the_time_limit(sarvam):
    sarvam(TWO, slow_s=1.0)
    loop = asyncio.get_running_loop()
    t0 = loop.time()
    assert await B.split_speakers(PCM, api_key="k", timeout_s=0.3) is None
    assert loop.time() - t0 < 0.9


async def test_no_key_or_no_audio_never_calls_sarvam(sarvam):
    seen = sarvam(TWO)
    assert await B.split_speakers(b"", api_key="k") is None
    assert await B.split_speakers(PCM, api_key="") is None
    assert seen == []
