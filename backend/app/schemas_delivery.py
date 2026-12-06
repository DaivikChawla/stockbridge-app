"""API shapes for the delivery app (prompt 25). The driver projection: names, places, counts and batches; never
prices, sales or selling rates (ARCHITECTURE section 5.3)."""
from __future__ import annotations

import uuid
from datetime import date
from typing import Literal

from pydantic import BaseModel, Field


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
    changed_in_version: int | None = Field(None, description="The plan version that last changed this stop")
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
