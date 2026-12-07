"""A sample route for the demo: 8 shops on one Bengaluru distributor route, Jayanagar to JP Nagar (synthetic data).

The numbers are made up but shaped like a real route: a few slow shops holding stock that
won't sell, faster shops nearby that will run out, one lot past the return window, and one
lot too close to expiry to move.

The shop keys (`sharma`, `bansal`, ...) are internal slugs kept from the first prototype: they seed the database
ids (`app.seed.load.sid`) and the tests, and nobody sees them. The names people see are the second field:

    sharma  Sri Sai Super Mart (the counter on the demo S24)   arora  Mahaveer Kirana
    bansal  Manjunatha Provisions                              verma  Basava General Stores
    school  New Hira Provisions                                sethi  Ganesh Kirana
    gill    Sri Lakshmi Stores                                 kaur   Raghavendra Stores
"""
from __future__ import annotations

from twin.twin import Lot, Policy, RouteTwin, Shop

SHOPS = [
    Shop("sharma", "Sri Sai Super Mart", 1.0, 1.2, 6000),
    Shop("bansal", "Manjunatha Provisions", 2.1, 0.8, 8000, spent_this_week=6240),
    Shop("school", "New Hira Provisions", 2.6, 2.0, 5000),
    Shop("gill", "Sri Lakshmi Stores", 3.5, 0.4, 7000),
    Shop("arora", "Mahaveer Kirana", 4.0, 1.5, 6000),
    Shop("verma", "Basava General Stores", 0.6, 3.0, 9000),
    Shop("sethi", "Ganesh Kirana", 1.4, 3.6, 6000),
    Shop("kaur", "Raghavendra Stores", 3.0, 3.2, 5000),
]

# (shop, item, units per day)
RATES = [
    # Horlicks: Sri Sai sells none, Manjunatha and New Hira sell steadily.
    ("sharma", "horlicks_500", 0.0), ("bansal", "horlicks_500", 0.43), ("school", "horlicks_500", 0.21),
    ("gill", "horlicks_500", 0.05), ("kaur", "horlicks_500", 0.10),
    # Good Day ₹20: slow at Sri Sai, fast at Manjunatha.
    ("sharma", "goodday_20", 0.29), ("bansal", "goodday_20", 1.7), ("arora", "goodday_20", 0.6),
    # Bread: sells but the lot is about to expire.
    ("sharma", "bread_400", 2.0), ("bansal", "bread_400", 3.0),
    # Bournvita: Sri Lakshmi is slow, Mahaveer and Raghavendra sell.
    ("gill", "bournvita_500", 0.05), ("arora", "bournvita_500", 0.40), ("kaur", "bournvita_500", 0.15),
    # Dettol: Basava overstocked, Ganesh sells.
    ("verma", "dettol_75", 0.10), ("sethi", "dettol_75", 0.50), ("kaur", "dettol_75", 0.20),
    # Everyday counter items at Sri Sai (used by the shop-app demo).
    ("sharma", "parle_g_10", 3.0), ("sharma", "parle_g_50", 0.2), ("sharma", "surf_10", 1.0), ("sharma", "surf_20", 0.6),
    ("sharma", "maggi_14", 2.5), ("sharma", "goodday_10", 1.2), ("sharma", "lays_10", 2.0), ("sharma", "dairymilk_10", 1.5),
    ("sharma", "tata_salt_1kg", 0.8),
]

LOTS = [
    Lot("L1", "sharma", "horlicks_500", "B2307", 9, 41),
    Lot("L2", "bansal", "horlicks_500", "B2311", 2, 60),
    Lot("L3", "sharma", "goodday_20", "G0418", 20, 25),
    Lot("L4", "bansal", "goodday_20", "G0422", 3, 40),
    Lot("L5", "sharma", "bread_400", "0712", 12, 2),
    Lot("L6", "gill", "bournvita_500", "B1981", 8, 33),
    Lot("L7", "verma", "dettol_75", "D554", 24, 52),
    Lot("L8", "sethi", "dettol_75", "D561", 5, 120),
    Lot("L9", "sharma", "parle_g_10", "P1101", 14, 120),
    Lot("L10", "sharma", "parle_g_50", "P1102", 4, 140),
    Lot("L11", "sharma", "surf_10", "S0901", 10, 400),
    Lot("L12", "sharma", "surf_20", "S0902", 6, 400),
    Lot("L13", "sharma", "maggi_14", "M0310", 8, 150),
    Lot("L14", "sharma", "goodday_10", "G0430", 12, 100),
    Lot("L15", "sharma", "lays_10", "C0201", 15, 60),
    Lot("L16", "sharma", "dairymilk_10", "D0101", 18, 200),
    Lot("L17", "sharma", "tata_salt_1kg", "T0505", 10, 600),
]

# Sample counter conversations for the shop-app demo (transcript, amount paid by UPI; None = cash).
SAMPLE_SALES = [
    ("bhaiya teen parle g ek surf dena", 50),
    ("ek good day ek surf de do", 30),
    ("do maggi aur ek lays", 38),
    ("ek dairy milk chocolate", 10),
    ("tata namak ek packet", None),
]



def _words(text: str) -> str:
    """Lower case, letters and digits only, single spaces: how a typed demo line is compared."""
    return " ".join("".join(c if c.isalnum() else " " for c in text.lower()).split())


# The demo panel's typed lines (task 24b). The server owns this list: a Simulated demo bill skips the microphone
# consent only when its words are one of these, never because the client says they were typed. Nothing is captured.
DEMO_TYPED_LINES = {_words(text): text for text, _ in SAMPLE_SALES}


def is_demo_typed(text: str) -> bool:
    return _words(text) in DEMO_TYPED_LINES


def demo_line(text: str) -> str | None:
    """The server's own copy of a typed demo line, or None when the words are not one of them."""
    return DEMO_TYPED_LINES.get(_words(text))

def build() -> RouteTwin:
    import copy
    shops = {s.id: copy.deepcopy(s) for s in SHOPS}
    lots = [copy.deepcopy(l) for l in LOTS]
    rates = {(s, i): r for s, i, r in RATES}
    return RouteTwin("Nandi Distributors · Route 4, Jayanagar to JP Nagar", (0.0, 0.0), shops, lots, rates,
                     policy=Policy(clearance_discount=0.6))
