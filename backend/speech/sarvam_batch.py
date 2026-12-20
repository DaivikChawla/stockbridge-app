"""p108: split one counter utterance into its speakers with Sarvam's Batch API (speaker labels).

The realtime socket can't label speakers on our Sarvam plan, but the Batch API can. After a final, the speech proxy
hands this module the utterance's audio, which it held in memory only. It goes to Sarvam as a WAV built in memory
(never written to disk, the database or logs), and Sarvam's speaker-labelled transcript comes back.

Fail-safe by design: any error, a refusal, one speaker, or more than `timeout_s` all return None, and the caller
keeps the utterance as one. This never raises.
"""
from __future__ import annotations

import asyncio
import io
import wave

import httpx

BATCH_URL = "https://api.sarvam.ai/speech-to-text/job/v1"
SAMPLE_RATE = 16000
POLL_S = 0.5
transport: httpx.AsyncBaseTransport | None = None  # tests swap in a MockTransport


def _wav(pcm: bytes) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SAMPLE_RATE)
        w.writeframes(pcm)
    return buf.getvalue()


def speaker_texts(result: dict) -> list[str]:
    """Sarvam's diarized entries, merged per speaker in the order each speaker first spoke."""
    entries = ((result or {}).get("diarized_transcript") or {}).get("entries") or []
    texts: dict[str, list[str]] = {}
    for e in entries:
        if not isinstance(e, dict):
            continue
        spk, text = str(e.get("speaker_id", "")), str(e.get("transcript") or "").strip()
        if spk and text:
            texts.setdefault(spk, []).append(text)
    return [" ".join(parts) for parts in texts.values()]


async def _run(pcm: bytes, api_key: str, base_url: str, language: str) -> list[str] | None:
    headers = {"api-subscription-key": api_key}
    async with httpx.AsyncClient(transport=transport, timeout=10.0) as c:
        r = await c.post(base_url, headers=headers, json={"job_parameters": {
            "model": "saaras:v4", "mode": "codemix", "language_code": language,
            "with_diarization": True, "num_speakers": 2}})
        r.raise_for_status()
        job = r.json()["job_id"]
        r = await c.post(f"{base_url}/upload-files", headers=headers, json={"job_id": job, "files": ["utterance.wav"]})
        r.raise_for_status()
        url = r.json()["upload_urls"]["utterance.wav"]["file_url"]
        r = await c.put(url, content=_wav(pcm), headers={"Content-Type": "audio/wav", "x-ms-blob-type": "BlockBlob"})
        r.raise_for_status()
        (await c.post(f"{base_url}/{job}/start", headers=headers)).raise_for_status()
        while True:
            status = (await c.get(f"{base_url}/{job}/status", headers=headers)).json()
            state = str(status.get("job_state", "")).lower()
            if state == "failed":
                return None
            if state == "completed":
                break
            await asyncio.sleep(POLL_S)
        outputs = [o["file_name"] for d in status.get("job_details") or [] if d.get("state") == "Success"
                   for o in d.get("outputs") or []]
        if not outputs:
            return None
        r = await c.post(f"{base_url}/download-files", headers=headers, json={"job_id": job, "files": outputs[:1]})
        r.raise_for_status()
        links = r.json()["download_urls"]
        result = (await c.get(links[outputs[0]]["file_url"])).json()
    texts = speaker_texts(result)
    return texts if len(texts) >= 2 else None


async def split_speakers(pcm: bytes, *, api_key: str, base_url: str = BATCH_URL, language: str = "hi-IN",
                         timeout_s: float = 10.0) -> list[str] | None:
    """One text per speaker (two or more), or None to keep the utterance as one. Never raises."""
    if not pcm or not api_key:
        return None
    try:
        async with asyncio.timeout(timeout_s):
            return await _run(pcm, api_key, base_url, language)
    except Exception:  # noqa: BLE001  fail-safe: Sarvam errors, refusals, bad JSON and the time limit alike
        return None
