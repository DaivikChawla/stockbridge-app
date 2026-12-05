"""The Simulated Tally CSV: its markers sit in ordinary columns, and no text cell can run as a spreadsheet formula."""
from __future__ import annotations

import csv
import io
from datetime import date

from docs_gen.pdf import DocView, Party
from docs_gen.tally import COLUMNS, tally_csv


def _view(simulated: bool, name: str = "Good Day Cashew 75 g") -> DocView:
    line = {"name": name, "batch_code": "GD-41", "qty": 3, "unit_price_paise": 2500, "amount_paise": 7500,
            "category": "biscuits"}
    return DocView(type="invoice", number="INV-101", status="exported", issued_on=date(2026, 12, 6),
                   supplier=Party("Nandi Distributors", "Bengaluru", "29ABCDE1234F1Z5"),
                   recipient=Party("=HYPERLINK(1)", "Jayanagar", None), lines=[line], simulated=simulated)


def test_columns_and_markers():
    rows = list(csv.DictReader(io.StringIO(tally_csv(_view(True)))))
    assert list(rows[0].keys()) == COLUMNS
    assert rows[0]["export"] == "Simulated Tally export" and rows[0]["simulated_approval"] == "yes"
    assert rows[0]["gst_rate_pct"] == "5" and rows[0]["amount_rupees"] == "75.00"
    assert list(csv.DictReader(io.StringIO(tally_csv(_view(False)))))[0]["simulated_approval"] == "no"


def test_text_cells_never_start_a_formula():
    row = list(csv.DictReader(io.StringIO(tally_csv(_view(True, name="+cmd|' /C calc'!A0")))))[0]
    assert row["party_name"].startswith("'=") and row["item"].startswith("'+")
