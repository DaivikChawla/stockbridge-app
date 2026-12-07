"""Ids and phones of the seeded demo route, for tests."""
from app.seed.load import DISTRIBUTOR_ID, ROUTE_ID, owner_phone, sid

ADMIN = "+919000000001"
ACCOUNTANT = "+919000000002"
DRIVER = "+919000000003"
CAFE_HELPER = "+919000000004"  # assigned to Dhillon and Goyal
SHARMA_OWNER = owner_phone(1)
BANSAL_OWNER = owner_phone(2)
DHILLON_OWNER = owner_phone(9)

SHARMA = sid("shop", "sharma")
BANSAL = sid("shop", "bansal")
DHILLON = sid("shop", "dhillon")
GOYAL = sid("shop", "goyal")
SHARMA_LOT = sid("lot", "L1")  # Horlicks B2307 at Sharma
BANSAL_LOT = sid("lot", "L2")
SHARMA_SALE = sid("sale", "sharma:0")
BANSAL_SALE = sid("sale", "bansal:0")

__all__ = ["DISTRIBUTOR_ID", "ROUTE_ID"]
NAYAK = sid("shop", "nayak")  # not onboarded yet: the helper sets it up on stage (beat F8)
