"""GST fields for the drafts. INDICATIVE: every value here must be checked by the team's CA before the demo.

HSN headings and rates are per catalogue category, as we read the rates after the September 2025 rate change
(CBIC notification 9/2025-Central Tax (Rate), in force from 22 Sep 2025). A category can hold items with
different HSN codes (staples: salt, atta, sugar), so those show "HSN per item" for the accountant. Prices in the
catalogue are tax-inclusive, so the taxable value is backed out of the amount. Intra-state (Karnataka) supply:
CGST and SGST, half each.
"""
from __future__ import annotations

from dataclasses import dataclass

STATE = "Karnataka"
STATE_CODE = "29"
SOURCE = "Indicative: HSN and rates to be checked by the accountant (CBIC notification 9/2025-CT(Rate))."

# category -> (HSN heading or None when it varies per item, GST rate %)
CATEGORY_GST: dict[str, tuple[str | None, float]] = {
    "bakery": ("1905", 0.0),         # bread
    "biscuits": ("1905", 5.0),
    "chocolates": ("1806", 5.0),
    "health drinks": ("1901", 5.0),  # malt-based food drinks
    "beverages": ("0902", 5.0),      # tea, coffee
    "dairy": ("0405", 5.0),          # butter, ghee
    "noodles": ("1902", 5.0),
    "snacks": ("2106", 5.0),         # namkeen, chips
    "spreads": ("2007", 5.0),
    "spices": ("0910", 5.0),
    "personal care": ("3401", 5.0),  # soap, toothpaste, shampoo: per item in practice
    "home care": ("3402", 18.0),     # detergents
    "staples": (None, 5.0),          # salt, atta, sugar, rice differ: HSN per item
}


@dataclass(frozen=True)
class TaxLine:
    hsn: str
    rate: float
    taxable_paise: int
    cgst_paise: int
    sgst_paise: int
    total_paise: int


def tax_line(category: str, amount_paise: int) -> TaxLine:
    hsn, rate = CATEGORY_GST.get(category, (None, 18.0))
    taxable = round(amount_paise * 100 / (100 + rate))
    tax = amount_paise - taxable
    cgst = tax // 2
    return TaxLine(hsn or "per item", rate, taxable, cgst, tax - cgst, amount_paise)
