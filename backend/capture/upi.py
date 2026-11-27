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

_AMOUNT = r"(?:₹|rs\.?|inr|रु\.?|रुपये)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"
_AMOUNT_AFTER = r"([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:₹|rs\.?|रुपये|रु\.?)"

# A credit: "received", "paid you", "credited", "जमा", "प्राप्त", "मिले", "भेजे" (sent to you).
_CREDIT = re.compile(
    r"received|paid you|credited|has sent you|sent you|प्राप्त|मिले|मिला|जमा|आपको .{0,20}भेजे|ਪ੍ਰਾਪਤ|ਮਿਲੇ")
# Anything that must never close a bill, even if a credit word also appears.
_NOT_CREDIT = re.compile(
    r"you paid|paid to|sent to|debited|request|requested|collect|refund|cashback|offer|reward|failed|declined|"
    r"pending|reminder|due|भुगतान किया|डेबिट|अनुरोध|रिफंड|कैशबैक|विफल|ਭੁਗਤਾਨ ਕੀਤਾ")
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


def parse(text: str, package: str | None = None, title: str = "") -> UpiCredit | None:
    """`text` and `title` from the notification; `package` from the posting app, when known."""
    full = unicodedata.normalize("NFC", f"{title} {text}").lower()
    app = app_from(package, full)
    if app is None or _NOT_CREDIT.search(full) or not _CREDIT.search(full):
        return None
    m = re.search(_AMOUNT, full) or re.search(_AMOUNT_AFTER, full)
    amount = _paise(m.group(1)) if m else None
    if amount is None:
        return None
    ref = _REF.search(full)
    return UpiCredit(amount, app, ref.group(1) if ref else None)
