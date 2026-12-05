"""The accountant's Tally export of a draft, as a CSV file (**Simulated**: nothing is sent to Tally).

One row per document line, in the columns of `docs/TALLY_EXPORT.md`. GST is split with `docs_gen.gst`, the same
helper the PDF uses, with the PDF's rule for which documents carry GST, so the two always agree. Every row says
"Simulated Tally export"; a draft approved from a Simulated answer (issue #60) says so in `simulated_approval`.
"""
from __future__ import annotations

import csv
import io

from docs_gen.gst import tax_line
from docs_gen.pdf import FILL, DocView, is_gst_doc, title_for

COLUMNS = ["export", "voucher_type", "voucher_number", "date", "party_name", "party_gstin", "item", "batch", "hsn",
           "gst_rate_pct", "qty", "rate_rupees", "taxable_rupees", "cgst_rupees", "sgst_rupees", "amount_rupees",
           "simulated_approval"]
EXPORT = "Simulated Tally export"  # every row says so: nothing is sent to Tally


def _text(v: str) -> str:
    """A spreadsheet must never read a name as a formula (CSV injection): such a cell starts with a quote mark."""
    return f"'{v}" if v[:1] in ("=", "+", "-", "@", "\t", "\r") else v


def _r(paise: int) -> str:
    return f"{paise / 100:.2f}"


def tally_csv(v: DocView) -> str:
    gst_doc = is_gst_doc(v)
    party = v.recipient  # the ledger the voucher posts against: the shop (or the brand for a claim)
    out = io.StringIO()
    w = csv.writer(out, lineterminator="\n")
    w.writerow(COLUMNS)
    for ln in v.lines:
        amount = int(ln["amount_paise"])
        t = tax_line(ln.get("category", ""), amount) if gst_doc else None
        w.writerow([EXPORT, title_for(v), _text(v.number), v.issued_on.isoformat(), _text(party.name),
                    _text(party.gstin or FILL), _text(str(ln["name"])), _text(str(ln["batch_code"])), t.hsn if t else "", f"{t.rate:g}" if t else "", ln["qty"],
                    _r(int(ln["unit_price_paise"])), _r(t.taxable_paise) if t else _r(amount),
                    _r(t.cgst_paise) if t else "0.00", _r(t.sgst_paise) if t else "0.00", _r(amount),
                    "yes" if v.simulated else "no"])
    return out.getvalue()
