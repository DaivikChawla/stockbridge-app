"""Read a UPI "money received" notification: amount, app, and the UPI reference if there is one.

The shop app reads notifications on the phone (prompt 20) and has its own copy of these rules. This server copy
lets us test the rules on fixtures and accept raw text from the app when its own parser is unsure.

Only credits count. Anything that reads as money going out, a collect request, a refund, cashback or an
offer returns None, so it can never close a bill. The payer's name and VPA are never returned or stored.
"""
from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass

PACKAGES = {
    "com.phonepe.app": "phonepe", "com.phonepe.app.business": "phonepe",
    "com.google.android.apps.nbu.paisa.user": "gpay", "com.google.android.apps.nbu.paisa.merchant": "gpay",
    "net.one97.paytm": "paytm", "com.paytm.business": "paytm",
    "in.org.npci.upiapp": "bhim",
}
NAMES = {"phonepe": "phonepe", "google pay": "gpay", "gpay": "gpay", "paytm": "paytm", "bhim": "bhim"}

_AMOUNT = re.compile(r"(?:₹|rs\.?|inr|रु\.?|रुपये)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)")
_AMOUNT_AFTER = re.compile(r"([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:₹|rs\.?|inr|रुपये|रु\.?)")
_BALANCE = re.compile(r"\b(?:balance|bal|avl|available)\b|बैलेंस|शेष")
_FRAGMENT_BREAK = re.compile(r"[\n|;]|,(?![0-9])|(?<!rs)(?<!no)\.\s+")

# A credit: "received", "paid you", "credited", "जमा", "प्राप्त", "मिले", "भेजे" (sent to you).
_CREDIT = re.compile(
    r"received|paid (?:to\s+)?you\b|credited|has sent you|sent you|प्राप्त|मिले|मिला|जमा|आपको .{0,20}भेजे|ਪ੍ਰਾਪਤ|ਮਿਲੇ")
# Anything that must never close a bill, even if a credit word also appears.
_NOT_CREDIT = re.compile(
    r"you paid|paid to(?!\s+you\b)|sent to|debited|request|collect|refund|cashback|offer|reward|failed|declined|"
    r"pending|reminder|\bdue\b|\botp\b|one time password|verification code|भुगतान किया|डेबिट|अनुरोध|रिफंड|कैशबैक|विफल|"
    r"ओटीपी|ਭੁਗਤਾਨ ਕੀਤਾ")
_REF = re.compile(r"(?:upi\s*ref(?:erence)?\.?\s*(?:no\.?|number|id)?|ref\.?\s*(?:no\.?)?|utr)\s*[:#-]?\s*([0-9]{10,16})")


@dataclass(frozen=True)
class UpiCredit:
    amount_paise: int
    upi_app: str
    ref: str | None = None


def _paise(raw: str) -> int | None:
    try:
        rupees, _, frac = raw.replace(",", "").partition(".")
        v = int(rupees) * 100 + int((frac + "00")[:2] or 0)
    except ValueError:
        return None
    return v if 0 < v <= 10_000_000 else None  # ₹1 lakh cap: a counter sale, not a transfer


def app_from(package: str | None, text: str) -> str | None:
    if package and package in PACKAGES:
        return PACKAGES[package]
    low = text.lower()
    return next((v for k, v in NAMES.items() if k in low), None)


def _credit_amount(text: str) -> int | None:
    """A credit amount must share a fragment with a credit word, before any balance fragment."""
    balance = _BALANCE.search(text)
    fragments = _FRAGMENT_BREAK.split(text[:balance.start()] if balance else text)
    if balance:
        fragments = fragments[:-1]  # the last fragment was describing the balance
    values = {_paise(match.group(1)) for fragment in fragments if _CREDIT.search(fragment)
              for pattern in (_AMOUNT, _AMOUNT_AFTER) for match in pattern.finditer(fragment)}
    values.discard(None)
    return values.pop() if len(values) == 1 else None


def parse(text: str, package: str | None = None, title: str = "") -> UpiCredit | None:
    """`text` and `title` from the notification; `package` from the posting app, when known."""
    full = unicodedata.normalize("NFC", f"{title}. {text}").lower()
    app = app_from(package, full)
    if app is None or _NOT_CREDIT.search(full):
        return None
    amount = _credit_amount(full)
    if amount is None:
        return None
    ref = _REF.search(full)
    return UpiCredit(amount, app, ref.group(1) if ref else None)
