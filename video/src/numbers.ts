// Every number the video shows or says, in one place, with its label and source.
// Change a number here and the overlays and the captions follow. Keep in step with
// video/VOICEOVER.md, docs/submission/deck/deck.html and the README.
export const numbers = {
  /** Kirana stores in India, crore. Source: AICPDF; DPIIT/ONDC (docs/research/MARKET.md). */
  kiranaCroreLow: 1.3,
  kiranaCroreHigh: 1.4,
  /** Expired and damaged stock uncollected in Kerala, April 2026, crore. Source: AICPDF via Madhyamam and South First. */
  keralaCrore: 5,
  /** Demo seed (Synthetic): stock at risk on the route, rupees; the Horlicks credit note, rupees. */
  atRisk: 5018,
  creditNote: 2160,
  /** Sale-capture eval (Synthetic, backend/evals/results/REPORT.md): UPI test bills. */
  upiBills: 224,
  wrongWordsOnly: 46,
  wrongWithChecksum: 0,
  savedRight: 216,
  /** Calibrated distributor backtest (Synthetic): shops, years, change in expired stock, lakh a year before and after. */
  backtestShops: 200,
  backtestYears: 1,
  expiredDropPct: 96,
  expiredBeforeLakh: 24.9,
  expiredAfterLakh: 0.94,
  /** Our estimate: fee per active shop a month, rupees, paid by the distributor. */
  feePerShop: 150,
} as const;
