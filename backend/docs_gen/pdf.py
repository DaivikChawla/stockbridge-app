"""Render a document draft as a PDF (fpdf2, core fonts, no system libraries).

Every page says it is a DRAFT for the accountant. GST fields appear where the document type needs them:
- invoice (distributor to the receiving shop): tax invoice fields (GSTIN of both parties, HSN, taxable value,
  CGST and SGST, place of supply);
- credit note (distributor to the returning shop): the same, plus the original invoice reference;
- clearance bill (one shop to another): a tax invoice if the seller has a GSTIN, else a bill of supply (no tax);
- brand claim (distributor to the brand): not a GST document; batch, expiry and quantity for the claim.
A missing GSTIN or invoice number is printed as "to be filled by the accountant", never invented.
"""
from __future__ import annotations

from dataclasses import dataclass
from datetime import date

from fpdf import FPDF

from docs_gen.gst import SOURCE, STATE, STATE_CODE, tax_line

TITLES = {"credit_note": "Credit note", "invoice": "Tax invoice", "clearance_bill": "Tax invoice",
          "brand_claim": "Brand claim: expired or near-expiry stock"}
FILL = "to be filled by the accountant"
DISCLAIMER = ("DRAFT for the accountant. Not a tax document until the accountant checks and posts it. "
              "Prepared by Stockbridge from approved stock moves.")
SIMULATED = ("SIMULATED APPROVAL: an owner's yes behind this draft was given from the dashboard's demo panel, "
             "not by the owner. Do not post it.")


@dataclass(frozen=True)
class Party:
    name: str
    address: str
    gstin: str | None


@dataclass(frozen=True)
class DocView:
    type: str
    number: str
    status: str
    issued_on: date
    supplier: Party
    recipient: Party
    lines: list[dict]  # item lines from the document row, plus "category", "expiry_on"
    synthetic: bool = True
    simulated: bool = False  # a yes behind it came from the dashboard's demo panel (issue #60)


def rupees(paise: int) -> str:
    sign = "-" if paise < 0 else ""
    p = abs(paise)
    return f"{sign}Rs. {p // 100:,}.{p % 100:02d}"


def _safe(s: str) -> str:
    """Core PDF fonts are Latin-1: replace what they can't draw (the rupee sign, curly quotes)."""
    return (s.replace("₹", "Rs. ").replace("×", "x").replace("’", "'").replace("–", "-")
            .encode("latin-1", "replace").decode("latin-1"))


def title_for(v: DocView) -> str:
    if v.type == "clearance_bill" and not v.supplier.gstin:
        return "Bill of supply (clearance sale between shops)"
    return TITLES[v.type]


def is_gst_doc(v: DocView) -> bool:
    """Invoices and credit notes carry GST; a clearance bill only when the selling shop is GST-registered."""
    return v.type in ("invoice", "credit_note") or (v.type == "clearance_bill" and bool(v.supplier.gstin))


def render(v: DocView) -> bytes:
    pdf = FPDF(format="A4")
    pdf.set_auto_page_break(True, margin=18)
    pdf.add_page()
    pdf.set_title(_safe(f"{title_for(v)} {v.number}"))
    w = pdf.epw

    pdf.set_fill_color(235, 235, 235)
    pdf.set_font("Helvetica", "B", 9)
    pdf.multi_cell(w, 5, _safe(DISCLAIMER + (f"\n{SIMULATED}" if v.simulated else "")), border=1, fill=True,
                   new_x="LMARGIN", new_y="NEXT")
    if v.synthetic:
        pdf.set_font("Helvetica", "", 8)
        pdf.multi_cell(w, 4, "Synthetic demo data.", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(3)

    pdf.set_font("Helvetica", "B", 15)
    pdf.cell(w, 8, _safe(title_for(v)), new_x="LMARGIN", new_y="NEXT")
    pdf.set_font("Helvetica", "", 10)
    pdf.cell(w, 5, _safe(f"No. {v.number}    Date {v.issued_on.isoformat()}    Status {v.status.upper()}"),
             new_x="LMARGIN", new_y="NEXT")
    gst_doc = is_gst_doc(v)
    if v.type != "brand_claim":
        pdf.cell(w, 5, _safe(f"Place of supply: {STATE} ({STATE_CODE})"), new_x="LMARGIN", new_y="NEXT")
    if v.type == "credit_note":
        pdf.cell(w, 5, _safe(f"Against original invoice: {FILL}. Reason: goods returned before expiry "
                             "(sec. 34 CGST Act)."), new_x="LMARGIN", new_y="NEXT")
    pdf.ln(2)

    left, right = ("From", "To")
    half = w / 2
    y = pdf.get_y()
    for i, (label, party) in enumerate(((left, v.supplier), (right, v.recipient))):
        pdf.set_xy(pdf.l_margin + i * half, y)
        pdf.set_font("Helvetica", "B", 10)
        pdf.cell(half, 5, label, new_x="LEFT", new_y="NEXT")
        pdf.set_font("Helvetica", "", 9)
        pdf.multi_cell(half - 4, 4.5, _safe(f"{party.name}\n{party.address}\nGSTIN: {party.gstin or FILL}"),
                       new_x="LEFT", new_y="NEXT")
    pdf.set_y(max(pdf.get_y(), y + 24))
    pdf.ln(2)

    if gst_doc:
        cols = [("Item", 50), ("Batch", 18), ("HSN", 16), ("Qty", 10), ("Rate", 20), ("Taxable", 22),
                ("GST %", 12), ("CGST", 16), ("SGST", 16)]
    elif v.type == "brand_claim":
        cols = [("Item", 72), ("Batch", 25), ("Expiry", 25), ("Qty", 15), ("Unit", 22), ("Amount", 25)]
    else:
        cols = [("Item", 80), ("Batch", 25), ("Qty", 15), ("Rate", 30), ("Amount", 34)]
    pdf.set_font("Helvetica", "B", 8)
    for name, cw in cols:
        pdf.cell(cw, 6, name, border=1, fill=True)
    pdf.ln()
    pdf.set_font("Helvetica", "", 8)
    tot = {"taxable": 0, "cgst": 0, "sgst": 0, "amount": 0}
    for ln in v.lines:
        amount = int(ln["amount_paise"])
        tot["amount"] += amount
        if gst_doc:
            t = tax_line(ln.get("category", ""), amount)
            tot["taxable"] += t.taxable_paise
            tot["cgst"] += t.cgst_paise
            tot["sgst"] += t.sgst_paise
            vals = [ln["name"], ln["batch_code"], t.hsn, str(ln["qty"]), rupees(ln["unit_price_paise"]),
                    rupees(t.taxable_paise), f"{t.rate:g}", rupees(t.cgst_paise), rupees(t.sgst_paise)]
        elif v.type == "brand_claim":
            vals = [ln["name"], ln["batch_code"], ln.get("expiry_on") or "", str(ln["qty"]),
                    rupees(ln["unit_price_paise"]), rupees(amount)]
        else:
            vals = [ln["name"], ln["batch_code"], str(ln["qty"]), rupees(ln["unit_price_paise"]), rupees(amount)]
        for (_, cw), val in zip(cols, vals, strict=True):
            pdf.cell(cw, 6, _safe(str(val))[:40], border=1)
        pdf.ln()
    pdf.ln(2)
    pdf.set_font("Helvetica", "B", 10)
    if gst_doc:
        pdf.cell(w, 5, _safe(f"Taxable value {rupees(tot['taxable'])}   CGST {rupees(tot['cgst'])}   "
                             f"SGST {rupees(tot['sgst'])}"), new_x="LMARGIN", new_y="NEXT")
    label = {"credit_note": "Credit to the shop", "brand_claim": "Claim value (at distributor price)"}.get(
        v.type, "Total")
    pdf.cell(w, 6, _safe(f"{label}: {rupees(tot['amount'])}"), new_x="LMARGIN", new_y="NEXT")
    pdf.ln(3)
    pdf.set_font("Helvetica", "", 8)
    if gst_doc:
        pdf.multi_cell(w, 4, _safe(SOURCE + " Prices are tax-inclusive; taxable value is backed out."))
    elif v.type == "clearance_bill":
        pdf.multi_cell(w, 4, "The selling shop has no GSTIN on file: bill of supply, no tax charged. "
                             "The accountant confirms the seller's registration.")
    else:
        pdf.multi_cell(w, 4, "For the brand's expiry or damage claim. Attach the batch photos and the shop's "
                             "count when filing.")
    pdf.ln(4)
    pdf.cell(w, 5, "Checked and posted by the accountant: ____________________   Date: ___________")
    return bytes(pdf.output())
