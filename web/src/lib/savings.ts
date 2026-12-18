/**
 * The distributor's savings sum (p63), the one the deck's business model slide argues: what expiry costs a distributor
 * a year, what Stockbridge would save of it, and what our fee costs. Every input is the visitor's own choice; the
 * defaults are the deck's worked example (a ₹15 Cr distributor with 200 active shops, MARKET.md section 9).
 */

/** Our proposed price: ₹150 per active shop a month, paid by the distributor (an estimate, MARKET.md section 9). */
export const FEE_PER_SHOP_MONTH = 150;

export type SavingsInput = {
  /** Sales to shops a year, in crore rupees. */
  salesCr: number;
  activeShops: number;
  /** Share of sales that expires unsold today, in percent. */
  expiryPct: number;
  /** Share of that expiry loss Stockbridge saves, net of clearance discounts, in percent. */
  savedPct: number;
};

export type SavingsResult = {
  /** All in rupees a year. */
  lossToday: number;
  saving: number;
  fee: number;
  net: number;
  /** Saving divided by the fee; 0 when there is no fee. */
  multiple: number;
  /** The share of today's loss Stockbridge must save just to cover its fee, in percent (can exceed 100). */
  breakEvenPct: number;
};

const CRORE = 10_000_000;

export function savings({ salesCr, activeShops, expiryPct, savedPct }: SavingsInput, feePerShopMonth = FEE_PER_SHOP_MONTH): SavingsResult {
  const lossToday = (salesCr * CRORE * expiryPct) / 100;
  const saving = (lossToday * savedPct) / 100;
  const fee = activeShops * feePerShopMonth * 12;
  return {
    lossToday,
    saving,
    fee,
    net: saving - fee,
    multiple: fee > 0 ? saving / fee : 0,
    breakEvenPct: lossToday > 0 ? (fee / lossToday) * 100 : Infinity,
  };
}

/**
 * The share of the expiry loss our distributor simulation saved, net of clearance discounts, in percent, from the
 * committed eval metrics `net_saved` and `expired_value_baseline`. Null when either is missing.
 */
export function simulatedSavedPct(netSaved: number | null | undefined, baseline: number | null | undefined): number | null {
  if (netSaved == null || baseline == null || baseline <= 0) return null;
  return (netSaved / baseline) * 100;
}

/** The choices each stepper walks through, smallest first. */
export const SALES_CR = [2.5, 5, 10, 15, 25, 50, 100] as const;
export const SHOPS = [50, 100, 150, 200, 300, 500, 1000] as const;
export const EXPIRY_PCT = [0.5, 1, 1.5, 2, 3] as const;
export const SAVED_PCT = [10, 25, 50, 75, 90] as const;

export const DEFAULTS: SavingsInput = { salesCr: 15, activeShops: 200, expiryPct: 1.5, savedPct: 50 };

/** The next or previous choice in a list, staying on the ends. */
export function step<T extends number>(list: readonly T[], value: T, by: -1 | 1): T {
  const i = list.indexOf(value);
  const j = Math.min(list.length - 1, Math.max(0, (i < 0 ? 0 : i) + by));
  return list[j];
}
