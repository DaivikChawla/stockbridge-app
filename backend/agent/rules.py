"""Pure agent rules shared by the database agent (app/agent) and the in-memory prototype: the owner's message,
lot resolution, the next van day. No I/O here, so every rule is unit-tested on its own.
"""
from __future__ import annotations

from dataclasses import dataclass
from datetime import date, timedelta

# Agent settings. Code constants, not distributor policy, so the planner's Policy stays unchanged.
DECLINE_MEMORY_DAYS = 14  # "don't offer Horlicks to Arora for 14 days"
REMINDER_HOURS = 4  # first reminder in the app
WHATSAPP_AFTER_HOURS = 8  # then the WhatsApp fallback (Simulated)
MAX_ROUNDS = 4  # a cycle stops re-planning after this many rounds
STEPS = ("detect", "refuse", "memory", "plan", "ask", "approve", "partial", "decline", "expire", "remind",
         "fallback", "replan", "commit", "route", "recover", "done")


def next_visit(visit_days: list[int], after: date, lead_days: int = 2) -> date:
    """The first van day strictly after `after` (visit_days are ISO weekdays, 1 = Monday)."""
    if not visit_days:
        return after + timedelta(days=lead_days)
    for k in range(1, 8):
        d = after + timedelta(days=k)
        if d.isoweekday() in visit_days:
            return d
    return after + timedelta(days=lead_days)  # pragma: no cover


def plural(n: int, word: str) -> str:
    """ "1 move", "2 moves": every count in the Agent log reads as English."""
    return f"{n} {word}" if n == 1 else f"{n} {word}s"


def day_label(d: date) -> str:
    return f"{d.day} {d.strftime('%b')}"


def rate_words(weekly: float) -> str:
    """A receiver's own selling rate in words: never "about 0 a week" for a slow seller."""
    if round(weekly) >= 1:
        return f"You sell about {round(weekly)} a week."
    if weekly > 0:
        return f"You sell about 1 every {round(1 / weekly)} weeks."
    return "You have not sold any lately."


def ask_text(kind: str, mode: str, qty: int, label: str, batch: str, expiry: date, unit_cost: int, unit_price: int,
             weekly: float, van_day: date, already: int = 0) -> tuple[str, dict]:
    """(English text for the trace, params for the app's own message key). Privacy rule: a receiver sees only
    its own selling rate, never the giving shop's name or sales. `already`: units this receiver already agreed to
    take of the item in this run; the question is then for `qty` more."""
    exp, van = day_label(expiry), f"{van_day.strftime('%A')} {day_label(van_day)}"
    params = {"qty": qty, "item": label, "batch": batch, "expiry_on": expiry.isoformat(), "van_on": van_day.isoformat(),
              "unit_price_paise": unit_price * 100}
    if kind == "give":
        if mode == "take_back":
            params["credit_paise"] = qty * unit_cost * 100
            return (f"{qty} × {label} (batch {batch}, expiry {exp}) won't sell here before expiry. Return them on "
                    f"{van}'s visit? Credit note ₹{qty * unit_cost:,}."), params
        params["amount_paise"] = qty * unit_price * 100
        return (f"{qty} × {label} (expiry {exp}) is past the return window. A nearby shop can sell it. "
                f"Sell at ₹{unit_price} each (₹{qty * unit_price:,})?"), params
    params["weekly_sales"] = round(weekly)  # the apps' and WhatsApp's own templates read the whole number
    rate = rate_words(weekly)
    what = f"{qty} × {label}"
    if already > 0:
        params["already_agreed"] = already
        what = f"{qty} more × {label} (already agreed: {already})"
    if mode == "take_back":
        return (f"{what}, expiry {exp}. {rate} Add to {van}'s delivery at ₹{unit_price} each?"), params
    params["distributor_price_paise"] = unit_cost * 100
    return (f"{what} at clearance price ₹{unit_price} (distributor price ₹{unit_cost}), expiry {exp}. "
            f"{rate} Accept for {van}?"), params


# What a receiving shop's request may carry (task 22): its own numbers only. Anything else is dropped on the way
# out (REST and events), so a field added to the producer later can't leak the giving shop's name or sales.
TAKE_PARAMS = frozenset({"qty", "item", "batch", "expiry_on", "van_on", "unit_price_paise", "weekly_sales",
                         "distributor_price_paise", "item_id", "reduced", "already_agreed"})


# A failed stop's new-van-day question (task c3) goes to both owners of a move with the same words: no shop, no price.
RESCHEDULE_PARAMS = frozenset({"qty", "item", "item_id", "from_on", "van_on", "change"})


def shown_params(kind: str, params: dict) -> dict:
    """The message params as the asked shop sees them: a take keeps only [TAKE_PARAMS], a reschedule only
    [RESCHEDULE_PARAMS]."""
    if kind == "take":
        return {k: v for k, v in params.items() if k in TAKE_PARAMS}
    if kind == "reschedule":
        return {k: v for k, v in params.items() if k in RESCHEDULE_PARAMS}
    return dict(params)


@dataclass(frozen=True)
class Take:
    request_id: str
    move_id: str
    accepted: int
    rate: float  # receiver's units per day: the fastest seller is filled first


def allocate(supply: int, takes: list[Take]) -> dict[str, int]:
    """Share the holder's yes among receivers who said yes, fastest seller first, each capped at what it
    accepted (ARCHITECTURE §4 step 5). Returns move_id → units. Never more than supply in total."""
    out: dict[str, int] = {}
    left = max(0, supply)
    for t in sorted(takes, key=lambda t: (-t.rate, t.move_id)):
        q = min(left, max(0, t.accepted))
        out[t.move_id] = q
        left -= q
    return out
