"""A host that keeps an unfilled secret as "" (Render's `sync: false`) must not crash the start or blank the demo code."""
from app.config import Settings


def test_blank_typed_settings_take_their_defaults(monkeypatch) -> None:
    for name in ("DEMO_MODE", "DEMO_RESET_ENABLED", "DEMO_OTP", "LLM_TIMEOUT_S", "STOCKBRIDGE_MODEL", "TTS_CACHE_DIR"):
        monkeypatch.setenv(name, "")
    s = Settings(_env_file=None)
    assert s.demo_mode is False and s.demo_reset_enabled is False
    assert s.demo_otp == "123456"
    assert s.llm_timeout_s == 4.0
    assert s.stockbridge_model and s.tts_cache_dir


def test_blank_stays_blank_where_the_default_is_blank(monkeypatch) -> None:
    monkeypatch.setenv("NVIDIA_API_KEY", "")
    monkeypatch.setenv("DEMO_MODE", "true")
    s = Settings(_env_file=None)
    assert s.nvidia_api_key == "" and s.demo_mode is True
