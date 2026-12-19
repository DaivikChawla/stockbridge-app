"""API request and response shapes. One schema per audience where audiences differ (ARCHITECTURE §8.1).

Money is integer paise, times are UTC (`*_at`), calendar dates are IST (`*_on`).
"""
from __future__ import annotations

import uuid
from datetime import UTC, date, datetime
from typing import Annotated, Literal

from pydantic import AfterValidator, AwareDatetime, BaseModel, ConfigDict, Field, StringConstraints

from app.models.enums import ConsentKind, LotSource, Role, StockCountStatus
from app.models.enums import Locale as LocaleEnum

Phone = Annotated[str, StringConstraints(pattern=r"^\+[1-9][0-9]{7,14}$")]
Slug = Annotated[str, StringConstraints(pattern=r"^[a-z0-9_]{2,40}$")]
Paise = Annotated[int, Field(ge=0)]
LocalNames = dict[LocaleEnum, list[str]]


def _utc(d: datetime) -> datetime:
    return d.replace(tzinfo=UTC) if d.tzinfo is None else d.astimezone(UTC)


# Every time the API returns is UTC, whatever the database session's time zone.
Utc = Annotated[datetime, AfterValidator(_utc)]


class Out(BaseModel):
    model_config = ConfigDict(from_attributes=True)


# ---------------------------------------------------------------- auth


class OtpRequest(BaseModel):
    phone: Phone


class OtpRequested(BaseModel):
    simulated: bool = Field(description="True in demo mode: no SMS is sent and the code is fixed")
    label: str | None = Field(None, description='"Simulated OTP" when simulated')


class OtpVerify(BaseModel):
    phone: Phone
    code: Annotated[str, StringConstraints(pattern=r"^[0-9]{4,8}$")]


class UserOut(Out):
    id: uuid.UUID
    phone: str
    name: str
    role: Role
    helper_org: str | None = None
    locale: LocaleEnum
    disabled: bool = False


class DistributorBrief(Out):
    id: uuid.UUID
    name: str
    synthetic: bool = Field(description="Seeded demo data: clients show a 'Synthetic data' tag")


class ShopBrief(Out):
    id: uuid.UUID
    name: str
    route_id: uuid.UUID


class RouteBrief(Out):
    id: uuid.UUID
    name: str


class Me(BaseModel):
    user: UserOut
    distributor: DistributorBrief
    shops: list[ShopBrief]
    routes: list[RouteBrief]


class SessionOut(BaseModel):
    token: str
    token_type: Literal["bearer"] = "bearer"
    expires_at: Utc
    simulated_otp: bool
    me: Me
    session_id: str = Field(
        "", description="This sign-in's own id (also the token's `sid` claim). A new one at every sign-in, even for the "
                        "same user in the same second: the apps bind consent checks, pushes and queued sends to it")


# ---------------------------------------------------------------- distributor, routes, shops, users


class Policy(BaseModel):
    """Twin policy (twin.Policy). Unknown keys are rejected."""

    model_config = ConfigDict(extra="forbid")
    return_window_days: int = Field(30, ge=0, le=365)
    min_sell_days: int = Field(7, ge=0, le=365)
    lead_days: int = Field(2, ge=0, le=30)
    clearance_discount: float = Field(0.6, gt=0, le=1)
    rate_window_days: int = Field(14, ge=1, le=90)
    horizon_days: int = Field(90, ge=1, le=730)


class DistributorOut(Out):
    id: uuid.UUID
    name: str
    city: str
    gstin: str | None
    policy: Policy
    synthetic: bool


class DistributorUpdate(BaseModel):
    policy: Policy


class RouteOut(Out):
    id: uuid.UUID
    name: str
    depot_lat: float
    depot_lng: float
    visit_days: list[int]
    twin_today: date | None = Field(None, description="Demo only: the pinned 'today' of the seed")


class ShopOut(Out):
    id: uuid.UUID
    route_id: uuid.UUID
    name: str
    shop_type: str
    address: str
    lat: float
    lng: float
    languages: list[LocaleEnum]
    weekly_budget_paise: int
    spent_this_week_paise: int
    budget_left_paise: int
    onboarded_at: Utc | None


class ShopCreate(BaseModel):
    route_id: uuid.UUID
    name: Annotated[str, StringConstraints(min_length=2, max_length=80)]
    shop_type: Annotated[str, StringConstraints(min_length=2, max_length=40)]
    address: Annotated[str, StringConstraints(min_length=2, max_length=200)]
    lat: float = Field(ge=-90, le=90)
    lng: float = Field(ge=-180, le=180)
    languages: list[LocaleEnum] = Field(default_factory=lambda: [LocaleEnum.en, LocaleEnum.hi])
    weekly_budget_paise: Paise = 0


class ShopUpdate(BaseModel):
    name: Annotated[str, StringConstraints(min_length=2, max_length=80)] | None = None
    shop_type: Annotated[str, StringConstraints(min_length=2, max_length=40)] | None = None
    address: Annotated[str, StringConstraints(min_length=2, max_length=200)] | None = None
    lat: float | None = Field(None, ge=-90, le=90)
    lng: float | None = Field(None, ge=-180, le=180)
    languages: list[LocaleEnum] | None = None
    weekly_budget_paise: Paise | None = None


class ShopSetup(BaseModel):
    """What the owner or a JanAI Café helper sets while onboarding a shop (journey h)."""

    weekly_budget_paise: Paise = Field(description="The weekly reorder budget the agent must stay within")


HelperOrg = Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=80)]


class UserCreate(BaseModel):
    phone: Phone
    name: Annotated[str, StringConstraints(min_length=1, max_length=80)]
    role: Role
    helper_org: HelperOrg | None = Field(None, description="Set for JanAI Café helpers: they never see bills. "
                                                           "Leave out for a shop's own counter helper.")
    locale: LocaleEnum = LocaleEnum.en
    shop_ids: list[uuid.UUID] = Field(default_factory=list)
    route_ids: list[uuid.UUID] = Field(default_factory=list)


class UserUpdate(BaseModel):
    name: Annotated[str, StringConstraints(min_length=1, max_length=80)] | None = None
    role: Role | None = None
    helper_org: HelperOrg | None = None
    locale: LocaleEnum | None = None
    disabled: bool | None = None
    shop_ids: list[uuid.UUID] | None = Field(None, description="Replaces the user's shop assignments")
    route_ids: list[uuid.UUID] | None = Field(None, description="Replaces the user's route assignments")


class UserDetail(UserOut):
    shop_ids: list[uuid.UUID]
    route_ids: list[uuid.UUID]


# ---------------------------------------------------------------- catalogue, batches, lots


class CatalogueItemOut(Out):
    """What a shop sees: retail price, aliases and local names. No distributor cost."""

    id: str
    name: str
    pack: str
    category: str
    mrp_paise: int
    shelf_life_days: int
    aliases: list[str]
    local_names: LocalNames
    active: bool


class CatalogueItemAdmin(CatalogueItemOut):
    unit_cost_paise: int


class CatalogueItemCreate(BaseModel):
    id: Slug
    name: Annotated[str, StringConstraints(min_length=1, max_length=80)]
    pack: Annotated[str, StringConstraints(min_length=1, max_length=40)]
    category: Annotated[str, StringConstraints(min_length=1, max_length=40)]
    mrp_paise: Paise
    unit_cost_paise: Paise
    shelf_life_days: int = Field(gt=0, le=3650)
    aliases: list[str] = Field(default_factory=list)
    local_names: LocalNames = Field(default_factory=dict)


class CatalogueItemUpdate(BaseModel):
    name: str | None = None
    pack: str | None = None
    category: str | None = None
    mrp_paise: Paise | None = None
    unit_cost_paise: Paise | None = None
    shelf_life_days: int | None = Field(None, gt=0, le=3650)
    aliases: list[str] | None = None
    local_names: LocalNames | None = None
    active: bool | None = None


class BatchOut(Out):
    id: uuid.UUID
    item_id: str
    batch_code: str
    expiry_on: date
    mfg_on: date | None


class BatchCreate(BaseModel):
    item_id: Slug
    batch_code: Annotated[str, StringConstraints(min_length=1, max_length=40)]
    expiry_on: date
    mfg_on: date | None = None


class LotView(BaseModel):
    id: uuid.UUID
    shop_id: uuid.UUID
    batch_id: uuid.UUID
    item_id: str
    item_name: str
    pack: str
    batch_code: str
    expiry_on: date
    days_to_expiry: int
    qty: int
    reserved_qty: int
    source: LotSource
    version: int
    stock_changed_at: Utc


class ImportRowError(BaseModel):
    row: int = Field(description="1-based data row (the header is row 0)")
    field: str | None = None
    message: str


class ImportResult(BaseModel):
    simulated: Literal[True] = True
    label: Literal["Simulated import"] = "Simulated import"
    shop_id: uuid.UUID
    rows: int
    batches_created: int
    batches_reused: int
    lots_created: int
    lots_topped_up: int
    already_loaded: bool = Field(False, description="Sample bill only: this shop had already loaded it; nothing changed")


# ---------------------------------------------------------------- sales (read only in prompt 12)


class SaleLineOut(Out):
    item_id: str
    qty: int
    unit_price_paise: int
    heard: str | None


class SaleEditOut(Out):
    """One change to a bill (task 21): who changed it, when, and what it was before."""

    at: Utc
    editor_role: Literal["owner", "helper"]
    before: list[SaleLineOut]
    before_total_paise: int
    before_status: str
    after_total_paise: int
    after_status: str


class SaleOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    mode: str
    status: str
    paid_paise: int | None
    total_paise: int
    payment_source: str
    parser: str
    checksum_result: str
    client_created_at: Utc
    lines: list[SaleLineOut]
    question: dict | None = Field(None, description="When status is needs_answer: the one question to ask. "
                                  "`kind: pack` → pick one of `options` for `line`; `kind: confirm` → yes/no on "
                                  "`bill` (the items that add up), with `left_out` shown; `kind: split` → tap one of `baskets` "
                                  "(each a whole bill; answer `item_id: basket:<n>`)")
    version: int = Field(1, description="Send it back with an edit; another change in between is a 409")
    created_at: Utc | None = Field(None, description="When the server made the bill")
    settled_at: Utc | None = Field(None, description="When the bill was first saved or cash-confirmed; the "
                                   "10-minute edit window starts here")
    captured_by: Literal["owner", "helper"] = Field("owner", description="Who made the bill: with `mode`, how it "
                                                    "was captured (Auto, Manual, or by the counter helper)")
    upi_app: str | None = Field(None, description="The UPI app of the payment on this bill, if any")
    taps: int = Field(0, description="How many one-tap answers this bill needed")
    on_khata: bool = Field(False, description="The customer took it on credit (a khata entry is tied to this bill)")
    editable: bool = Field(False, description="Whether `POST /sales/{id}/edit` accepts a change now")
    editable_until: Utc | None = Field(None, description="When the edit window closes; null when the bill can't be "
                                       "changed, or (a flagged bill) can be fixed at any time")
    edits: list[SaleEditOut] = Field(default_factory=list, description="Changes after the bill was made, newest "
                                     "first. Filled on `GET /sales/{id}` and the edit's answer only")


class SalePage(BaseModel):
    items: list[SaleOut]
    next_cursor: str | None


# ---------------------------------------------------------------- counter capture (prompt 14)

UtteranceId = Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9_.:-]{1,64}$")]


class HeardIn(BaseModel):
    """Text from the phone's on-device speech recognizer (the free path). Audio never leaves the phone here."""

    text: Annotated[str, StringConstraints(min_length=1, max_length=500)]
    utterance_id: UtteranceId = Field(description="Made on the phone per final result; a re-send is ignored")
    locale: LocaleEnum | None = None


class CounterLineOut(Out):
    id: uuid.UUID
    qty: int
    candidates: list[str]
    heard: str | None
    parser: str
    heard_at: Utc
    sale_id: uuid.UUID | None
    utterance_id: str | None = None


class CounterOut(BaseModel):
    session_id: uuid.UUID | None
    status: str | None
    lines: list[CounterLineOut] = Field(description="Heard lines not yet on a bill, oldest first")
    cash_total_paise: int | None = Field(None, description="What a cash bill of these lines would come to, when "
                                         "every line has one pack; else null (ask first)")


class HeardOut(BaseModel):
    counter: CounterOut
    parser: str
    fallback: str | None = Field(None, description="`rules` when the LLM was slow or down")
    sale: SaleOut | None = Field(None, description="A bill this line completed (a payment that came first)")
    timings_ms: dict[str, int]


class CounterClose(BaseModel):
    """Auto mode, cash: turn the lines the owner saw into a cash bill. The owner has seen the total and confirms."""

    owner_confirmed: bool
    line_ids: list[uuid.UUID] = Field(min_length=1, max_length=30, description="The lines shown (GET /counter)")
    total_paise: int = Field(ge=0, description="The cash total shown (GET /counter cash_total_paise)")


class CounterEdit(BaseModel):
    """Clear the open bill or set quantities on its unbilled lines. A quantity of zero removes the line."""

    clear: bool = False
    quantities: dict[uuid.UUID, Annotated[int, Field(ge=0, le=50)]] = Field(default_factory=dict, max_length=30)
    utterance_ids: list[UtteranceId] = Field(default_factory=list, max_length=100)


class PaymentIn(BaseModel):
    """A UPI 'money received' notification, from the shop app's listener (or the demo's Simulated payment)."""

    shop_id: uuid.UUID
    amount_paise: int | None = Field(None, gt=0, le=10_000_000)
    upi_app: Literal["phonepe", "gpay", "paytm", "bhim", "simulated"] | None = None
    text: Annotated[str, StringConstraints(max_length=500)] | None = Field(
        None, description="Demo mode only: raw notification text, parsed here and not stored. In production the "
        "phone parses it and drops the payer's name first")
    title: Annotated[str, StringConstraints(max_length=200)] = ""
    package: Annotated[str, StringConstraints(max_length=100)] | None = None
    posted_at: AwareDatetime = Field(description="The notification's time on the phone (stored; matching uses "
                                     "the server's clock)")
    notification_hash: Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9_-]{16,128}$")] | None = None


class PaymentOut(BaseModel):
    status: Literal["saved", "needs_answer", "flagged", "waiting", "ignored"]
    payment_id: uuid.UUID | None
    amount_paise: int | None
    upi_app: str | None
    sale: SaleOut | None
    prompt_manual: bool = Field(False, description="Nothing was heard for this payment: show Manual mode")
    simulated: bool = False
    timings_ms: dict[str, int] = Field(default_factory=dict)


class ManualItem(BaseModel):
    item_id: str
    qty: int = Field(ge=1, le=50)


class SaleEditIn(BaseModel):
    """Change a bill's items (task 21). UPI bills are checked against the amount paid again (never saved on a
    guess); a cash bill takes the new total, with the owner's confirmation."""

    items: list[ManualItem] = Field(min_length=1, max_length=30)
    version: int = Field(ge=1, description="The `version` of the bill the owner saw")
    owner_confirmed: bool = False
    confirmed_total_paise: int | None = Field(None, ge=0, description="Cash bills: the new total the owner saw")


class ParseIn(BaseModel):
    """Manual mode's spoken items: turned into lines, nothing written. The words are never stored or logged."""

    text: Annotated[str, StringConstraints(min_length=1, max_length=500)]
    locale: LocaleEnum | None = None


class ParsedLineOut(BaseModel):
    qty: int
    candidates: list[str] = Field(description="Item ids; more than one = the pack is unclear, ask the owner")
    heard: str | None


class ParseOut(BaseModel):
    lines: list[ParsedLineOut]
    parser: str


class TopItemOut(BaseModel):
    """One of the shop's most-sold items, for Manual mode's tiles. `units` 0 = padded from the catalogue."""

    item_id: str
    units: int
    bills: int


class DemoLineOut(BaseModel):
    id: int
    text: str
    paid_paise: int | None = Field(None, description="What the customer pays for this line in the demo story, to pre-fill "
                                   "the Simulated amount; null for a cash line")


class ManualSaleIn(BaseModel):
    """Manual mode: the owner says or taps the items. Same checksum as Auto mode."""

    shop_id: uuid.UUID
    text: Annotated[str, StringConstraints(min_length=1, max_length=500)] | None = None
    items: list[ManualItem] | None = Field(None, min_length=1, max_length=30)
    paid_paise: int | None = Field(None, gt=0, le=10_000_000)
    payment_source: Literal["upi", "cash", "simulated_upi"]
    owner_confirmed: bool = False
    payment_id: uuid.UUID | None = Field(None, description="A `waiting` payment this bill is for")
    notification_hash: Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9_-]{16,128}$")] | None = None
    upi_app: Literal["phonepe", "gpay", "paytm", "bhim", "simulated"] | None = None
    client_created_at: AwareDatetime | None = None
    confirmed_total_paise: int | None = Field(None, ge=0, description="Cash: the total the owner saw and "
                                              "confirmed; another total is a 409 `total_changed`")
    khata_label: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=60)] | None = \
        Field(None, description="Cash only: the customer took it on credit. The bill and its khata entry are "
              "made together")
    typed: bool = Field(False, description="Deprecated (task 24b): ignored for consent. Typed words are treated "
                                           "like spoken ones and need the microphone consent; use `demo_line`")
    demo_line: int | None = Field(None, ge=0, description="Demo mode only: one of the server's own demo lines "
                                  "(`GET /counter/demo-lines`), instead of `text` or `items`. The server supplies the "
                                  "words, so no microphone consent is needed. Only with `simulated_upi` and no "
                                  "`payment_id` or `notification_hash` (task 24b)")


class SaleAnswer(BaseModel):
    """The owner's one tap: a pack for `line` (kind pack), or yes/no (kind confirm)."""

    line: int | None = Field(None, ge=0)
    item_id: str | None = None
    confirm: bool | None = None
    version: int | None = Field(None, ge=1, description="The bill's `version` when the question was shown; a newer "
                                "bill is a 409 `not_waiting`, so a late tap never answers a different question")


# ---------------------------------------------------------------- consents and stock counts


class ConsentGrant(BaseModel):
    kind: ConsentKind
    text_version: Annotated[str, StringConstraints(pattern=r"^[a-z_]+-v[0-9]+$")] = Field(examples=["mic-v1"])
    locale: LocaleEnum


class ConsentOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    user_id: uuid.UUID
    kind: ConsentKind
    text_version: str
    locale: LocaleEnum
    granted_at: Utc
    revoked_at: Utc | None
    assisted_by_user_id: uuid.UUID | None
    live: bool


class ConsentStatus(BaseModel):
    """What the distributor sees: whether each kind is live. No text, language or people."""

    kind: ConsentKind
    live: bool
    since: Utc | None


class StockCountCreate(BaseModel):
    lot_id: uuid.UUID
    counted_qty: int = Field(ge=0, le=100_000)
    observed_at: AwareDatetime = Field(description="When the helper counted, on the device, with its UTC offset")


class StockCountOut(Out):
    id: uuid.UUID
    shop_id: uuid.UUID
    lot_id: uuid.UUID
    counted_qty: int
    system_qty: int
    observed_at: Utc
    status: StockCountStatus
    counted_by_user_id: uuid.UUID
    created_at: Utc


class StockCountPage(BaseModel):
    items: list[StockCountOut]
    next_cursor: str | None


class DemoResetOut(BaseModel):
    simulated: Literal[True] = True
    today: date
    counts: dict[str, int]


class Health(BaseModel):
    status: Literal["ok", "unavailable"]
    database: bool
    schema_current: bool | None = Field(None, description="readyz only: the database is at the code's Alembic head")
