from unittest.mock import patch

import httpx
import pytest

from app.api.whatsapp_help import HELP, ask_help, owner_shop
from app.config import get_settings
from app.db import sessionmaker
from tests.demo_ids import BANSAL, BANSAL_OWNER, SHARMA, SHARMA_OWNER


def test_help_fallback_on_provider_failure(monkeypatch):
    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "test")
    monkeypatch.setenv("WHATSAPP_HELP_GROQ_MODEL", "test")
    with patch("httpx.post", side_effect=httpx.ConnectError("unavailable")):
        assert ask_help("help") == HELP


@pytest.mark.db
async def test_stock_is_limited_to_verified_owner(seeded, client, monkeypatch):
    monkeypatch.setenv("WHATSAPP_HELP_ENABLED", "true")
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", "x" * 24)
    headers = {"Authorization": "Bearer " + "x" * 24}
    payload = {"message_id": "test", "sender_phone": SHARMA_OWNER, "text": "stock Maggi"}
    async with sessionmaker()() as session:
        target = await owner_shop(session, SHARMA_OWNER)
        assert target is not None and target[1] == SHARMA
        assert await owner_shop(session, "+919999999999") is None
        other = await owner_shop(session, BANSAL_OWNER)
        assert other is not None and other[1] == BANSAL and other != target
    good = await client.post("/v1/inbound/whatsapp/help", headers=headers, json=payload)
    assert good.status_code == 200 and "Your shop stock" in good.json()["reply_text"]
    payload["sender_phone"] = "+919999999999"
    bad = await client.post("/v1/inbound/whatsapp/help", headers=headers, json=payload)
    assert "verified shop owner" in bad.json()["reply_text"]
    assert (await client.post("/v1/inbound/whatsapp/help", json=payload)).status_code == 401
