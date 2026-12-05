# The Simulated Tally export (prompt 29)

**Simulated.** Nothing is sent to Tally. Once the accountant approves a draft on the dashboard (`POST /v1/documents/{id}/approve-export`), the office can download it as a CSV (`GET /v1/documents/{id}/tally`, file `<number>-tally-simulated.csv`). The accountant imports it by hand.

There is one row per line of the draft. The GST split comes from `backend/docs_gen/gst.py`. The rule for which documents carry GST is the PDF's own (`is_gst_doc`), so the CSV and the PDF always agree. The HSN codes and rates are **indicative** and must be checked by the accountant.

| Column | Meaning |
|---|---|
| `export` | Always `Simulated Tally export` |
| `voucher_type` | Credit note, Tax invoice, Bill of supply (clearance sale between shops), or Brand claim |
| `voucher_number` | The draft's number, e.g. `CN-101` |
| `date` | The date it was drafted (IST), `YYYY-MM-DD` |
| `party_name`, `party_gstin` | Who the voucher posts against: the shop, the buying shop, or the brand's claims desk. A missing GSTIN reads "to be filled by the accountant" |
| `item`, `batch` | The item and its batch code |
| `hsn`, `gst_rate_pct` | Empty when the document carries no GST |
| `qty`, `rate_rupees` | Units and the price per unit |
| `taxable_rupees`, `cgst_rupees`, `sgst_rupees`, `amount_rupees` | The amount is tax-inclusive. Taxable value and tax are backed out of it, CGST and SGST half each (intra-state, Karnataka) |
| `simulated_approval` | `yes` when an owner's yes behind the draft came from the dashboard's demo panel (issue #60). Do not post such a voucher |
