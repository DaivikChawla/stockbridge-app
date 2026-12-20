"""Settings from the environment (and backend/.env). Secrets never have defaults."""
from __future__ import annotations

from functools import lru_cache
from pathlib import Path
from typing import Any

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND = Path(__file__).resolve().parents[1]


def async_url(url: str) -> str:
    """Supabase hands out postgresql:// URLs; we always talk to Postgres through psycopg 3."""
    for prefix in ("postgresql+psycopg://", "postgresql://", "postgres://"):
        if url.startswith(prefix):
            return "postgresql+psycopg://" + url[len(prefix):]
    return url


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=BACKEND / ".env", extra="ignore")

    database_url: str = Field(default="", description="Supabase session pooler URL (see backend/.env.example)")
    jwt_secret: str = ""
    jwt_ttl_hours: int = 12
    # Demo mode: fixed OTP (shown as "Simulated OTP" in the apps) and POST /v1/demo/reset. Off unless set.
    demo_mode: bool = False
    demo_otp: str = "123456"
    # A second, separate switch for POST /v1/demo/reset on a deployment (task 31): off unless set, even in demo mode.
    demo_reset_enabled: bool = False
    # p88, all off unless set: a shared secret the reset must send as X-Demo-Reset-Secret (the dashboard's Reset
    # button doesn't send it, so setting this turns that button off), a minimum gap between resets, and a lock that
    # stops the seeded demo accounts being demoted, re-scoped or disabled.
    demo_reset_secret: str = ""
    demo_reset_cooldown_s: int = 0
    demo_lock_seeded_users: bool = False
    manual_stock_intake_enabled: bool = False
    voice_stock_intake_enabled: bool = False
    bill_photo_stock_intake_enabled: bool = False
    db_pool_size: int = 5
    db_max_overflow: int = 2
    # FCM push (prompt 13): path to the Firebase service-account JSON, kept outside the repo. Unset → push off.
    fcm_credentials_file: str = ""
    # Retention (ADR-015): idempotency keys 7 days (the outbox can sit offline over a weekend), events 30 days.
    idempotency_ttl_hours: int = 168
    event_retention_days: int = 30
    # Capture (prompt 14). No key → the rule parser and the on-device speech path only.
    nvidia_api_key: str = ""
    nim_base_url: str = "https://integrate.api.nvidia.com/v1"
    # Task 36: the 14 Dec comparison on our key (bolt-e4b, the old default, answers HTTP 400 "DEGRADED" since 13 Dec).
    # This one, rules first, saved the most bills correct at the deadline; it needs thinking off (see speech/llm.py).
    stockbridge_model: str = "nvidia/nemotron-3.5-super-vl-120b-a12b"
    # Accuracy over speed (Daivik, 14 Dec): the model's p50 was 1.86 s and p90 about 3.8 s, so 4 s keeps nearly every
    # answer. A payment that arrives meanwhile waits for the parse (capture_flow.wait_for_parses). Late or failed:
    # the rule parser's lines.
    llm_timeout_s: float = 4.0
    # Send `chat_template_kwargs: {enable_thinking: false}` (reasoning models otherwise spend the token budget
    # thinking and return no answer). A model that refuses the field gets the call again without it.
    llm_thinking_off: bool = True
    sarvam_api_key: str = ""
    sarvam_ws_url: str = "wss://api.sarvam.ai/speech-to-text-realtime/ws"
    # p71: ask Sarvam for speaker labels; a final with two voices becomes one utterance per voice, so two customers
    # who speak without a pause stay apart. Off unless set; without labels nothing changes.
    sarvam_diarization: bool = False
    # p108: after a Sarvam final, send its audio (held in memory only) to Sarvam's Batch API for speaker labels;
    # two speakers make one utterance each. Off unless set; any error or a wait over 10 s keeps it as one.
    sarvam_batch_split_enabled: bool = False
    # Owner messaging (prompt 16). Lyzr answers owners' questions when both are set; else the NIM model.
    lyzr_api_key: str = ""
    lyzr_agent_id: str = ""
    lyzr_base_url: str = "https://agent-prod.studio.lyzr.ai/v3"
    # Voice replies: Sarvam Bulbul text to speech. Audio of our own messages is cached here (never user audio).
    sarvam_tts_url: str = "https://api.sarvam.ai/text-to-speech"
    sarvam_tts_model: str = "bulbul:v3"
    sarvam_tts_speaker: str = "shubh"
    tts_cache_dir: str = str(BACKEND / ".cache" / "tts")
    # WhatsApp (p67): the bridge in whatsapp-bridge/ sends from a linked phone number. Unset: WhatsApp stays simulated.
    whatsapp_bridge_url: str = ""
    whatsapp_bridge_token: str = ""
    # The distributor's order desk on WhatsApp: a sent shop order is copied there as a message. Unset: no copy.
    whatsapp_order_to: str = ""
    # Demo: every agent question also goes on WhatsApp (not only to owners who answer there), and owner messages go to
    # this one number instead of the seeded owners' phones (which are not real WhatsApp numbers).
    whatsapp_ask_all: bool = False
    whatsapp_demo_to: str = ""
    # Demo: send a random 6-digit login OTP to WHATSAPP_DEMO_TO via the bridge; DEMO_OTP stays as fallback.
    whatsapp_otp_enabled: bool = False
    # Opt-in inbound WhatsApp bill-photo draft extraction (p82). Creates draft reply only; never writes stock.
    whatsapp_inbound_enabled: bool = False
    whatsapp_inbound_shop_map: str = ""  # optional comma-separated digits:shop_uuid bindings
    # Opt-in autonomous WhatsApp stock writes (p90): add/edit/confirm/cancel drafts + shop activity history.
    whatsapp_write_enabled: bool = False
    # Optional Groq OCR / WhatsApp help settings (read from backend/.env as well as process env).
    bill_photo_groq_api_key: str = ""
    bill_photo_groq_model: str = ""
    whatsapp_help_groq_model: str = ""
    whatsapp_help_enabled: bool = False
    # Speech eval (prompt 17): local folder of the team-recorded clips (docs/field/recording_protocol.md).
    speech_clips_dir: str = ""

    @model_validator(mode="before")
    @classmethod
    def _blank_is_default(cls, data: Any) -> Any:
        """A blank variable (a host that keeps an unfilled secret as "", like Render) takes the default when the default
        isn't blank, so DEMO_MODE= or DEMO_OTP= neither crashes the start nor sets an empty code. A setting whose
        default is blank keeps "" as before (perf_local blanks NVIDIA_API_KEY= on purpose)."""
        if isinstance(data, dict):
            fields = cls.model_fields
            return {k: v for k, v in data.items()
                    if not (v == "" and k in fields and fields[k].default not in ("", None))}
        return data

    @property
    def sqlalchemy_url(self) -> str:
        return async_url(self.database_url)

    def check(self) -> None:
        missing = [n for n, v in (("DATABASE_URL", self.database_url), ("JWT_SECRET", self.jwt_secret)) if not v]
        if missing:
            raise RuntimeError(f"Set {', '.join(missing)} in backend/.env (see backend/.env.example).")
        if len(self.jwt_secret) < 32:
            raise RuntimeError("JWT_SECRET must be at least 32 characters.")


@lru_cache
def get_settings() -> Settings:
    return Settings()
