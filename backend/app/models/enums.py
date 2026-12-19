"""Fixed value sets, shared by the tables (as CHECK constraints) and the API schemas (as enums)."""
from __future__ import annotations

from enum import StrEnum


class Role(StrEnum):
    shop_owner = "shop_owner"
    helper = "helper"
    distributor_admin = "distributor_admin"
    accountant = "accountant"
    delivery_partner = "delivery_partner"


class Locale(StrEnum):
    en = "en"
    hi = "hi"


class ConsentKind(StrEnum):
    microphone = "microphone"
    notification_access = "notification_access"
    data_use = "data_use"


class LotSource(StrEnum):
    opening = "opening"
    delivery = "delivery"
    move = "move"


class StockCountStatus(StrEnum):
    applied = "applied"
    flagged = "flagged"


class SaleMode(StrEnum):
    auto = "auto"
    manual = "manual"


class SaleStatus(StrEnum):
    saved = "saved"
    needs_answer = "needs_answer"
    flagged = "flagged"
    cash_confirmed = "cash_confirmed"
    voided = "voided"


class PaymentSource(StrEnum):
    upi = "upi"
    cash = "cash"
    simulated_upi = "simulated_upi"


class Parser(StrEnum):
    llm = "llm"
    rules = "rules"
    tiles = "tiles"


class ChecksumResult(StrEnum):
    match = "match"
    ask = "ask"
    mismatch = "mismatch"
    cash_confirm = "cash_confirm"
    empty = "empty"


class CounterStatus(StrEnum):
    open = "open"
    closed = "closed"
    expired = "expired"
    cleared = "cleared"


class UpiApp(StrEnum):
    phonepe = "phonepe"
    gpay = "gpay"
    paytm = "paytm"
    bhim = "bhim"
    simulated = "simulated"


def values(e: type[StrEnum]) -> list[str]:
    return [m.value for m in e]


# Value sets for tables that later prompts fill (agent, delivery, documents).
CYCLE_STATUS = ["pending", "running", "waiting_answers", "done", "failed"]
CYCLE_TRIGGER = ["manual", "schedule", "answer", "recovery"]
SOLVER = ["cp_sat", "greedy"]
PROPOSAL_STATUS = ["asking", "resolved"]
MOVE_MODE = ["take_back", "clearance"]
MOVE_STATUS = ["proposed", "approved", "picked_up", "delivered", "discrepancy", "cancelled"]
REQUEST_KIND = ["give", "take", "reschedule"]
REQUEST_STATUS = ["pending", "accepted", "partial", "declined", "cancelled", "expired"]
CANCEL_REASON = ["holder_declined", "offer_changed", "superseded", "expired"]
DOCUMENT_TYPE = ["credit_note", "invoice", "clearance_bill", "brand_claim"]
DOCUMENT_STATUS = ["draft", "revised", "void", "exported"]
STOP_ACTION = ["pick_up", "drop"]
STOP_STATUS = ["pending", "awaiting_owner", "done", "retry", "skipped"]
DELIVERY_STATUS = ["submitted", "confirmed", "disputed", "superseded"]
HANDOVER_STATUS = ["open", "confirmed", "refused", "superseded"]
REORDER_STATUS = ["suggested", "edited", "sent", "accepted"]
MEMORY_KIND = ["decline", "cap", "answer_time", "channel", "offer"]  # offer: p68, the owner asked to move a lot
ANSWER_CHANNEL = ["app", "whatsapp"]
DECLINE_REASON = ["no_space", "not_selling", "price", "have_enough"]  # the owner's optional reason for a No (task 22)
STOP_FAIL_REASON = ["shop_closed", "owner_absent", "owner_refused", "other"]
KHATA_SOURCE = ["voice", "tap"]
IDEMPOTENCY_STATUS = ["in_progress", "completed"]
DEVICE_APPS = ["shop", "delivery"]
DEVICE_PLATFORMS = ["android"]
