"""The NIM client: thinking off by default, a retry without it for a model that refuses the field, rules on failure."""
import json

import httpx
import pytest

from app.config import get_settings
from capture import capture
from speech import llm


@pytest.fixture
def nim(monkeypatch):
    monkeypatch.setenv("NVIDIA_API_KEY", "test-key")
    get_settings.cache_clear()
    sent: list[dict] = []
    yield sent
    llm.transport = None
    get_settings.cache_clear()


def _answer(content: str) -> httpx.Response:
    return httpx.Response(200, json={"choices": [{"message": {"content": content}}]})


def test_thinking_is_off_by_default(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        nim.append(json.loads(req.content))
        return _answer('{"ok": true}')

    llm.transport = httpx.MockTransport(handler)
    assert llm.chat_json("s", "u") == {"ok": True}
    assert nim[0]["chat_template_kwargs"] == {"enable_thinking": False}
    assert nim[0]["model"] == get_settings().stockbridge_model


def test_a_model_that_refuses_the_field_is_asked_again_without_it(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        body = json.loads(req.content)
        nim.append(body)
        if "chat_template_kwargs" in body:
            return httpx.Response(400, text='{"detail": "unknown field chat_template_kwargs"}')
        return _answer("plain answer")

    llm.transport = httpx.MockTransport(handler)
    assert llm.chat_text("s", "u") == "plain answer"
    assert len(nim) == 2 and "chat_template_kwargs" not in nim[1]


def test_another_400_is_not_retried_and_the_rules_bill(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        nim.append(json.loads(req.content))
        return httpx.Response(400, text='{"detail": "DEGRADED function cannot be invoked"}')

    llm.transport = httpx.MockTransport(handler)
    lines, who, answered = capture.parse_answered("Maggi two, Parle-G three")
    assert len(nim) == 1 and not answered and who == "rules"
    assert [(ln.candidates[0].split("_")[0], ln.qty) for ln in lines] == [("maggi", 2), ("parle", 3)]


def test_thinking_off_can_be_turned_off(nim, monkeypatch):
    monkeypatch.setenv("LLM_THINKING_OFF", "false")
    get_settings.cache_clear()

    def handler(req: httpx.Request) -> httpx.Response:
        nim.append(json.loads(req.content))
        return _answer('{"ok": 1}')

    llm.transport = httpx.MockTransport(handler)
    assert llm.chat_json("s", "u") == {"ok": 1}
    assert "chat_template_kwargs" not in nim[0]


def test_a_late_model_answer_leaves_the_rules_lines(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("late", request=req)

    llm.transport = httpx.MockTransport(handler)
    lines, who, answered = capture.parse_answered("a couple of Maggi", llm_timeout=0.01)
    assert not answered and who == "rules" and [ln.qty for ln in lines] == [2]


def test_an_unrelated_400_about_thinking_is_not_retried(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        nim.append(json.loads(req.content))
        return httpx.Response(400, text='{"detail": "thinking token budget exceeded"}')

    llm.transport = httpx.MockTransport(handler)
    assert llm.chat_json("s", "u") is None and len(nim) == 1


def test_chat_json_strips_think_blocks_before_parsing(nim):
    def handler(req: httpx.Request) -> httpx.Response:
        return _answer('<think>maybe {"wrong": 1}</think>\n{"ok": true}')

    llm.transport = httpx.MockTransport(handler)
    assert llm.chat_json("s", "u") == {"ok": True}
