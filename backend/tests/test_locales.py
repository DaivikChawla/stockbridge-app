"""English and Hindi only (ADR-020): Punjabi is gone from every language list the backend keeps."""
from app.models.enums import Locale
from messaging import explain
from messaging import templates as T
from speech import sarvam, tts


def test_locales_are_english_and_hindi():
    assert [loc.value for loc in Locale] == ["en", "hi"]
    assert T.LOCALES == ("en", "hi") and set(T.WEEKDAYS) == set(T.MONTHS) == {"en", "hi"}
    assert set(explain.LANG) == set(sarvam.LANGS) == set(tts.LANG) == {"en", "hi"}


def test_an_old_punjabi_request_falls_back_to_a_supported_language():
    assert T.render("sale.saved", "pa", {"total_paise": 5000, "lines": 2}).locale == "en"
