"""API shapes for the delivery app (prompt 25). The driver projection: names, places, counts and batches; never
prices, sales or selling rates (ARCHITECTURE section 5.3)."""
from __future__ import annotations

import uuid
from datetime import date
from typing import Literal

from pydantic import BaseModel, Field

from app.schemas import Utc


class DeliveryItem(BaseModel):
    move_id: uuid.UUID
    item_id: str
    name: str
    qty: int
    kind: Literal["pick_up", "drop"]
    lot_id: uuid.UUID
    batch_code: str | None = Field(None, description="The batch printed on the pack, to check at the shop")
    expiry_on: date | None = None


class DeliveryDocument(BaseModel):
    """A draft to hand over at this stop: type and number only (no amounts)."""

    id: uuid.UUID
    type: Literal["credit_note", "invoice", "clearance_bill", "brand_claim"]
    number: str
    handed_over: bool = Field(False, description="The driver ticked it as handed over with this stop's count")


class DeliveryStop(BaseModel):
    id: uuid.UUID
    seq: int = Field(description="The planner's order, 1 first; the number on the map pin")
    shop_id: uuid.UUID
    shop_name: str
    address: str
    lat: float
    lng: float
    action: Literal["pick_up", "drop"]
    status: Literal["pending", "awaiting_owner", "done", "retry", "skipped"]
    fail_reason: str | None = None
    counted: dict[str, int] | None = Field(None, description="The driver's count per move id while it waits for the "
                                                             "owner, or the confirmed count once done")
    changed_in_version: int | None = Field(None, description="The plan version that last changed this stop")
    submission_id: uuid.UUID | None = Field(None, description="The count waiting for the owner here: the driver sends "
                                                              "it with the code the owner reads out")
    items: list[DeliveryItem]
    documents: list[DeliveryDocument]


class DeliveryPlanOut(BaseModel):
    """Today's route for the delivery app: the latest plan version of the next van day, with what the map needs."""

    plan_id: uuid.UUID
    route_id: uuid.UUID
    route_name: str
    run_on: date
    version: int
    depot_lat: float
    depot_lng: float
    synthetic: bool = Field(description="The distributor's data is synthetic demo data (show a label)")
    stops: list[DeliveryStop]


# ---------------------------------------------------------------- the hand-over (task 26)


class CountLine(BaseModel):
    move_id: uuid.UUID
    counted_qty: int = Field(ge=0)


class StopCount(BaseModel):
    """The driver's count at a stop. Every line once; the batch checked against the packs; the papers handed over."""

    plan_version: int = Field(description="The plan version the driver counted on; 409 `plan_changed` if replaced")
    lines: list[CountLine] = Field(min_length=1)
    batch_checked: Literal[True] = Field(description="The driver checked the batch on the packs")
    handed_over_document_ids: list[uuid.UUID] = Field(default_factory=list)


class StopCountOut(BaseModel):
    """The count is in and waits for the owner's tap (or the code the owner reads out). No code here."""

    stop_id: uuid.UUID
    status: Literal["awaiting_owner", "done", "retry"]
    lines: list[CountLine]
    submission_id: uuid.UUID = Field(description="This count; every answer to it names it")


class StopOwnerAnswer(BaseModel):
    """The answer to one count, named by its `submission_id`: the shop's owner taps (the id their screen showed), or
    the driver sends `accept: true`, the id of their count and the four digits the owner read out. A count that is
    no longer the stop's current one is 409 `count_changed`: load it again."""

    accept: bool
    submission_id: uuid.UUID = Field(description="The count this answers, from the waiting count or the driver's count")
    code: str | None = Field(None, pattern=r"^\d{4}$")


class StopOwnerAnswerOut(BaseModel):
    stop_id: uuid.UUID
    status: Literal["done", "retry"]
    replanned: bool = Field(False, description="A short pick-up re-planned the day (the drop carries what was picked)")
    awaiting_owners: bool = Field(False, description="Refused: both owners are asked about the next van day")


class WaitingLine(BaseModel):
    move_id: uuid.UUID
    item_id: str
    name: str
    batch_code: str | None = None
    expected_qty: int
    counted_qty: int


class WaitingCount(BaseModel):
    """A count at this shop waiting for its owner: the shop's own lines, its papers and the code to read out."""

    stop_id: uuid.UUID
    submission_id: uuid.UUID = Field(description="This count: send it with the answer")
    action: Literal["pick_up", "drop"]
    lines: list[WaitingLine]
    documents: list[DeliveryDocument]
    code: str = Field(description="Read it out to the driver to confirm without a tap")
    code_expires_at: Utc = Field(description="After this the code stops working; the owner can still tap")
    submitted_at: Utc


class WaitingCountPage(BaseModel):
    items: list[WaitingCount]
