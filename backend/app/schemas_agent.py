"""API shapes for the agent, documents, reorder and khata (prompt 15). Money is paise; times UTC; dates IST."""
from __future__ import annotations

import uuid
from datetime import date
from typing import Any, Literal

from pydantic import AwareDatetime, BaseModel, Field

from app.schemas import Out, Utc

DeclineReason = Literal["no_space", "not_selling", "price", "have_enough"]  # models/enums.py DECLINE_REASON


class TraceLine(BaseModel):
    at: str
    step: str = Field(description="detect, refuse, memory, plan, ask, approve, partial, decline, expire, remind, "
                                  "fallback, replan, commit, route, recover, done")
    msg: str = Field(description="Plain English for the dashboard")
    round: int | None = None
    data: dict[str, Any] = {}


class AgentCycleOut(Out):
    id: uuid.UUID
    route_id: uuid.UUID
    status: str
    trigger: str
    value_at_risk_paise: int
    started_at: Utc | None = None
    finished_at: Utc | None = None
    created_at: Utc


class ProposalOut(Out):
    id: uuid.UUID
    round: int
    solver: str
    solve_ms: int
    status: str


class MoveOut(Out):
    id: uuid.UUID
    proposal_id: uuid.UUID
    lot_id: uuid.UUID
    from_shop_id: uuid.UUID
    to_shop_id: uuid.UUID
    item_id: str
    mode: str
    planned_qty: int
    approved_qty: int
    unit_price_paise: int
    status: str
    picked_qty: int | None = Field(None, description="Counted at the pick-up and confirmed by its owner (task 26)")
    delivered_qty: int | None = Field(None, description="Counted at the drop and confirmed by its owner. Below "
                                                        "`picked_qty` the move is a `discrepancy` for the office")
    run_on: date | None = None
    pending_run_on: date | None = Field(None, description="A failed stop's proposed new van day while both owners are "
                                                          "asked (task c3). `run_on` changes only after both say yes")
    version: int
    simulated: bool = Field(False, description="The approval used a Simulated answer from the dashboard's demo panel "
                                               "(the write-time `move.approved` audit row, ADR-025)")


class RequestOut(Out):
    """What one owner is asked. `message_params` hold only the asked shop's own numbers."""

    id: uuid.UUID
    proposal_id: uuid.UUID
    move_id: uuid.UUID | None = None
    lot_id: uuid.UUID = Field(description="The lot. A shop sees the real id only for its own lot; for another shop's lot "
                                       "(a take's lot is the giver's) it gets a stable stand-in id (task 24b)")
    shop_id: uuid.UUID
    kind: Literal["give", "take", "reschedule"] = Field(
        description="give or take: an offer. reschedule: a failed stop's new van day for a move already agreed (a yes "
                    "is accepted_qty = qty, a no is 0; nothing in between)")
    qty: int
    unit_price_paise: int
    message_key: str
    message_params: dict[str, Any]
    status: str
    cancel_reason: str | None = None
    expires_at: Utc
    created_at: Utc
    version: int
    accepted_qty: int | None = Field(None, description="The owner's answer, once answered: 0 = Decline, qty = "
                                                       "Approve, between = Only N")
    answered_at: Utc | None = Field(None, description="When the answer was given (the device's tap time)")
    simulated: bool = Field(False, description="Answered from the dashboard's demo panel (Simulated), not by the owner")
    reminded_at: Utc | None = Field(None, description="When the agent sent the in-app reminder")
    whatsapp_at: Utc | None = Field(None, description="When the WhatsApp fallback went (Simulated: nothing is sent)")
    decline_reason: DeclineReason | None = Field(None, description="The owner's optional reason for a No")
    document_ids: list[uuid.UUID] = Field(default_factory=list,
                                          description="Drafts that came of this request (its move, or for a give the "
                                                      "moves of its round and lot), only those this shop is party to")


class AgentCycleDetail(AgentCycleOut):
    """The accountant gets rounds, moves and requests, but no trace or at-risk list (they quote selling rates)."""

    at_risk: list[dict[str, Any]]
    trace: list[TraceLine]
    proposals: list[ProposalOut]
    moves: list[MoveOut]
    requests: list[RequestOut]


class CyclePage(BaseModel):
    items: list[AgentCycleOut]


class MovePage(BaseModel):
    items: list[MoveOut]


class RequestPage(BaseModel):
    items: list[RequestOut]


class AnswerCreate(BaseModel):
    accepted_qty: int = Field(ge=0, description="0 = Decline, qty = Approve, anything between = Only N")
    reason: DeclineReason | None = Field(None, description="Only with a Decline (accepted_qty 0): why, from the app's "
                                                           "optional chips")
    answered_at: AwareDatetime | None = Field(None, description="When the owner tapped, on the device (outbox)")
    channel: Literal["app", "whatsapp"] = Field("app", description="whatsapp = answered after the simulated "
                                                                   "WhatsApp fallback")


class SimulatedAnswerIn(BaseModel):
    accepted_qty: int = Field(ge=0, description="0 = Decline, qty = Approve, anything between = Only N")


class TickIn(BaseModel):
    now: AwareDatetime | None = Field(None, description="Demo mode only: pretend it is this time (reminders, expiry)")


class TickOut(BaseModel):
    steps: int
    simulated_clock: bool


class ShopMemoryOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    kind: Literal["decline", "cap", "answer_time", "channel"]
    item_id: str | None = None
    value: dict[str, Any]
    note: str
    expires_at: Utc | None = None
    created_at: Utc


class ShopMemoryPage(BaseModel):
    items: list[ShopMemoryOut]


class StopFail(BaseModel):
    reason: Literal["shop_closed", "owner_absent", "owner_refused", "other"]


class StopFailOut(BaseModel):
    stop_id: uuid.UUID
    status: str
    rescheduled_move_ids: list[uuid.UUID] = Field(
        description="Moves already on another van day. Always empty when a stop is reported: a new day needs both "
                    "owners' yes first (see pending_move_ids)")
    cancelled_move_ids: list[uuid.UUID]
    next_visit_on: date = Field(description="The proposed van day for the pending moves")
    pending_move_ids: list[uuid.UUID] = Field(default_factory=list,
                                              description="Moves whose new van day waits for both owners' yes, including "
                                                          "those asked when their other stop failed first")
    awaiting_owners: bool = Field(False, description="True when at least one move waits for its owners")


ChangeState = Literal["waiting_owners", "approved", "declined", "expired", "cancelled"]


class ChangeAnswerOut(BaseModel):
    shop_id: uuid.UUID
    request_id: uuid.UUID
    status: str = Field(description="The request's status: pending, accepted, declined, expired or cancelled")
    simulated: bool = Field(False, description="Answered from the dashboard's demo panel (Simulated), not by the owner")


class RouteChangeOut(BaseModel):
    """A failed stop's new van day for one move, and where both owners stand (task c3)."""

    move_id: uuid.UUID
    from_shop_id: uuid.UUID
    to_shop_id: uuid.UUID
    item_id: str
    qty: int
    from_run_on: date = Field(description="The van day the stop failed on; the move keeps it unless both say yes")
    to_run_on: date = Field(description="The proposed van day")
    state: ChangeState = Field(description="waiting_owners until both answer; approved = on to_run_on's van; declined "
                                           "or expired (no answer) = it stays on from_run_on; cancelled = the move "
                                           "was cancelled meanwhile")
    answers: list[ChangeAnswerOut] = Field(description="The giving shop's question first, then the receiver's")


class StopChangeOut(BaseModel):
    """The stop's moves' new van day at a glance: waiting_owners if any still waits, else the decided state."""

    state: ChangeState
    to_run_on: date
    waiting_on_shop_ids: list[uuid.UUID] = Field(default_factory=list)
    declined_by_shop_ids: list[uuid.UUID] = Field(default_factory=list)


class StopOut(Out):
    id: uuid.UUID
    seq: int
    shop_id: uuid.UUID
    action: str
    items: list[dict[str, Any]]
    status: str
    fail_reason: str | None = None
    change: StopChangeOut | None = Field(None, description="A failed stop's new van day and where the owners stand "
                                                           "(task c3); null when none was asked")


class RoutePlanOut(BaseModel):
    id: uuid.UUID
    route_id: uuid.UUID
    run_on: date
    version: int
    driver_user_id: uuid.UUID
    stops: list[StopOut]
    changes: list[RouteChangeOut] = Field(default_factory=list,
                                          description="New van days asked after a failed stop, from or to this day")
    awaiting_owners: bool = Field(False, description="True while any change on this day waits for an owner")


class AuditEventOut(Out):
    id: uuid.UUID
    actor_user_id: uuid.UUID | None = Field(None, description="null = the agent or the system")
    action: str
    entity: str
    entity_id: str
    at: Utc
    detail: dict[str, Any]


class AuditPage(BaseModel):
    items: list[AuditEventOut]


# ---------------------------------------------------------------- documents


class DocumentOut(Out):
    id: uuid.UUID
    type: Literal["credit_note", "invoice", "clearance_bill", "brand_claim"]
    number: str
    shop_id: uuid.UUID
    counterparty_shop_id: uuid.UUID | None = None
    move_id: uuid.UUID | None = None
    lot_id: uuid.UUID
    lines: list[dict[str, Any]]
    amount_paise: int
    status: Literal["draft", "revised", "void", "exported"]
    label: str
    approved_by_user_id: uuid.UUID | None = None
    approved_at: Utc | None = None
    created_at: Utc
    simulated: bool = Field(False, description="A yes behind this draft came from the dashboard's demo panel "
                                               "(Simulated), not from the owner. Shown on every view of it.")
    reversal_needed: bool = Field(False, description="Exported, then its move was cancelled: the accountant posts a "
                                                     "reversal; the export file is no longer served.")


class DocumentPage(BaseModel):
    items: list[DocumentOut]


# ---------------------------------------------------------------- reorder


class ReorderLine(BaseModel):
    item_id: str
    name: str
    qty: int = Field(ge=0)
    unit_price_paise: int
    amount_paise: int
    source: Literal["take_back", "fresh"] = Field(description="take_back = stock another shop on the route is "
                                                              "returning; fresh = new stock from the distributor")
    lot_id: uuid.UUID | None = None
    days_of_cover: float | None = None
    reason: str


class ReorderOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    for_on: date
    lines: list[ReorderLine]
    budget_left_paise: int
    total_paise: int
    status: Literal["suggested", "edited", "sent", "accepted"]
    over_budget_paise: int = Field(0, description="How far the sent order went over the weekly budget, with the "
                                                  "owner's explicit override; 0 inside the budget")
    created_at: Utc


class ReorderPage(BaseModel):
    items: list[ReorderOut]


class ReorderSendLine(BaseModel):
    item_id: str
    qty: int = Field(ge=0, le=500)


class ReorderSend(BaseModel):
    lines: list[ReorderSendLine] = Field(max_length=200)
    over_budget_accepted_paise: int = Field(0, ge=0, description="The overage the owner saw and accepted with "
                                                                "'Send anyway'. An order over the budget is refused "
                                                                "(409 over_budget) unless this equals its overage.")


# ---------------------------------------------------------------- khata


class KhataCreate(BaseModel):
    customer_label: str = Field(min_length=1, max_length=60)
    amount_paise: int = Field(description="Positive = given on credit (udhaar), negative = paid back")
    noted_at: AwareDatetime | None = None
    source: Literal["voice", "tap"] = Field("tap", description="voice = said aloud, read back by /khata/parse and "
                                                              "confirmed by a tap")


class KhataParsed(BaseModel):
    """What the owner said, read back before anything is written."""

    customer_label: str
    amount_paise: int = Field(description="Positive = udhaar given, negative = paid back")


class KhataHeard(BaseModel):
    text: str = Field(min_length=1, max_length=300, description="e.g. 'Sharma ji 120 udhaar'")
    noted_at: AwareDatetime | None = None


class KhataHeardSave(KhataHeard):
    read_back: KhataParsed | None = Field(
        None, description="What the app read back and the owner tapped to save (from `/khata/parse`). It must equal "
                          "what the words say; otherwise 409 `read_back_required` and nothing is written (task 24b)")


class KhataEntryOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    customer_label: str
    amount_paise: int
    source: Literal["voice", "tap"]
    noted_at: Utc
    sale_id: uuid.UUID | None = Field(None, description="The bill this entry came from (a cash bill on khata, or "
                                                        "the change to it when the bill was edited)")


class KhataBalance(BaseModel):
    customer_label: str
    balance_paise: int
    since: Utc | None = Field(None, description="When the current due started (the first entry after the balance "
                                                "was last zero or less); null when nothing is due")


class KhataBook(BaseModel):
    entries: list[KhataEntryOut]
    balances: list[KhataBalance]
    total_due_paise: int


# ---------------------------------------------------------------- the shop's own stock (task 23)

Fate = Literal["sells_in_time", "cutting_close", "will_expire", "claim"]


class StockLotOut(BaseModel):
    lot_id: uuid.UUID
    batch_code: str
    expiry_on: date
    days_to_expiry: int
    qty: int
    reserved_qty: int
    version: int
    stock_changed_at: Utc
    fate: Fate | None = Field(None, description="Null when the shop has no selling rate yet")
    unsold_at_expiry: int | None = Field(None, description="Units still on the shelf when this lot expires, at "
                                                           "this shop's own pace (first expiry first out)")
    offered_qty: int | None = Field(None, description="Units the owner asked the agent to move to another shop (p68); "
                                                      "null when none")


class StockItemOut(BaseModel):
    item_id: str
    name: str
    pack: str
    mrp_paise: int
    on_shelf: int
    per_day: float | None = Field(None, description="This shop's own units per day over the rate window; null "
                                                    "for a helper from the JanAI Café (no sales figures)")
    days_of_cover: float | None = Field(None, description="On shelf ÷ per day; null when nothing sold")
    sold_30d: int | None = None
    fate: Fate | None = Field(None, description="The worst fate of its lots")
    running_low: bool = False
    waiting_request_id: uuid.UUID | None = Field(None, description="An offer about this item waiting for the owner")
    waiting_request_kind: Literal["give", "take", "reschedule"] | None = None
    claim_document_id: uuid.UUID | None = Field(None, description="A brand claim drafted for one of its lots")
    lots: list[StockLotOut]


class ShopStockOut(BaseModel):
    shop_id: uuid.UUID
    today: date
    synthetic: bool = Field(description="Seeded demo sales: the app shows a 'Synthetic sales' tag")
    lead_days: int
    items: list[StockItemOut] = Field(description="Most urgent first: will expire or claim (soonest first), "
                                                  "cutting close, running low, sold out, then the rest by name")
    offer_min_days: int | None = Field(None, description="Minimum days until expiry for a new stock offer")


# ---------------------------------------------------------------- the weekly report (task 23)


class ReportDay(BaseModel):
    day: date
    sales_paise: int
    bills: int


class ReportItem(BaseModel):
    item_id: str
    name: str
    pack: str
    sold: int
    on_shelf: int


class ReportSaved(BaseModel):
    document_id: uuid.UUID
    type: Literal["credit_note", "clearance_bill", "brand_claim"]
    item_name: str
    qty: int
    amount_paise: int


class ReportSuggestion(BaseModel):
    kind: Literal["answer_offer", "order_less", "order_more", "none"] = Field(
        description="answer_offer: an offer is waiting; order_less: nothing sold of an item on the shelf; "
                    "order_more: the top seller will run out before the van; none")
    item_id: str | None = None
    item_name: str | None = None
    request_id: uuid.UUID | None = None


class WeeklyReportOut(BaseModel):
    shop_id: uuid.UUID
    start: date
    end: date = Field(description="The last IST day in the report (inclusive)")
    synthetic: bool
    simulated: bool = Field(False, description="At least one bill in the week was paid by simulated UPI (demo mode): "
                                               "the report and its shared image carry a 'Simulated' tag")
    first_week: bool = Field(description="No settled bill before or in the range: show the first-week state "
                                         "(a later week with no bills has first_week false and bills 0)")
    sales_paise: int
    bills: int
    upi_paise: int
    cash_paise: int = Field(description="Cash bills paid at the counter (bills on khata are not cash)")
    khata_paise: int = Field(description="Bills put on khata (owed, not collected)")
    days: list[ReportDay]
    top: list[ReportItem]
    slow: list[ReportItem]
    saved: list[ReportSaved] = Field(description="This shop's credit notes, clearance bills and brand claims "
                                                 "drafted in the range: drafts for the accountant, made when both "
                                                 "owners said yes")
    saved_paise: int = Field(description="Credit notes plus clearance bills drafted (claims not counted)")
    claimed_paise: int
    tapped: int = Field(description="Bills that needed a one-tap answer")
    flagged: int = Field(description="Bills that didn't add up")
    suggestion: ReportSuggestion


class RecoveryOut(BaseModel):
    """A moment something failed and the system recovered (failure drills, task 31). No words, no amounts."""
    seq: int
    occurred_at: Utc
    shop_id: uuid.UUID | None
    shop_name: str | None
    stage: str  # parse, stt, capture, sync, checksum
    fell_back_from: str
    to: str
    reason: str


class RecoveryPage(BaseModel):
    items: list[RecoveryOut]


class LotOfferIn(BaseModel):
    """p68: the owner asks the agent to move units of one lot to another shop on the route. 0 withdraws."""
    qty: int = Field(ge=0, le=100_000)


class LotOfferOut(BaseModel):
    lot_id: uuid.UUID
    offered_qty: int
    note: str

