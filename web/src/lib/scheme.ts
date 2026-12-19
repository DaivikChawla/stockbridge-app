/**
 * Scheme check (p65): should a shop take a salesman's "buy 12, get 1 free" offer? Pure and unit-tested
 * (scheme.test.ts). It uses each shop's own counter sales from the route twin, not an estimate, and when one shop
 * can't sell the extra in time it looks for room at the other sharing shops on the same van route.
 *
 * Every shop sells its current stock first (oldest first), then the scheme's units. A unit counts as sold only if it
 * sells by `shelfLifeDays - marginDays`, the same safety margin the agent keeps before expiry. A unit moved to
 * another shop arrives `leadDays` later, so that shop has that much less time to sell it.
 */
export type SchemeInput = {
  /** Packs the shop pays for in one scheme ("buy 12"). */
  buy: number;
  /** Packs free in one scheme ("get 1"). */
  free: number;
  /** How many times the shop takes the scheme. */
  times: number;
  /** Days from delivery to expiry for the new stock. */
  shelfLifeDays: number;
  /** Days before expiry by which stock must have sold (the agent's own margin). */
  marginDays: number;
  /** Days a move to another shop takes (the next van day). */
  leadDays: number;
};

export type ShopStock = {
  shopId: string;
  name: string;
  /** Units on the shelf now. */
  stock: number;
  /** This shop's own counter sales, units a day; null when it has none yet. */
  ratePerDay: number | null;
  /** The shop shares stock on the route (live data-use consent). */
  sharing: boolean;
};

export type PoolShare = { shopId: string; name: string; units: number };

export type Verdict = "take" | "pool" | "skip" | "unknown";

export type SchemeResult = {
  verdict: Verdict;
  /** Units delivered: times × (buy + free). */
  units: number;
  /** Free units in the deal. */
  freeUnits: number;
  /** Units the shop itself sells in time. */
  sellsHere: number;
  /** Units it can't sell in time. */
  leftover: number;
  /** Where the leftover could go on the van, most room first. */
  pool: PoolShare[];
  /** Units that would still expire after pooling. */
  stillExpire: number;
  /** Most schemes the shop could take with nothing expiring (here plus pooled), at most 99. */
  bestTimes: number;
  /** Days the shop's whole stock would last after taking it; null without a selling rate. */
  coverDays: number | null;
};

export const DEFAULT_SCHEME: Pick<SchemeInput, "buy" | "free" | "times"> = { buy: 12, free: 1, times: 1 };

/** Units a shop sells by `days` from now beyond what is already on its shelf. */
export function room(stock: number, ratePerDay: number | null, days: number): number {
  if (ratePerDay == null || ratePerDay <= 0 || days <= 0) return 0;
  return Math.max(0, Math.floor(ratePerDay * days) - stock);
}

export function checkScheme(input: SchemeInput, shop: ShopStock, others: ShopStock[]): SchemeResult {
  const perScheme = Math.max(0, input.buy) + Math.max(0, input.free);
  const units = Math.max(0, input.times) * perScheme;
  const freeUnits = Math.max(0, input.times) * Math.max(0, input.free);
  const sellBy = input.shelfLifeDays - input.marginDays;
  const coverDays = shop.ratePerDay && shop.ratePerDay > 0 ? (shop.stock + units) / shop.ratePerDay : null;

  if (shop.ratePerDay == null) {
    return { verdict: "unknown", units, freeUnits, sellsHere: 0, leftover: units, pool: [], stillExpire: units, bestTimes: 0, coverDays };
  }

  const hereRoom = room(shop.stock, shop.ratePerDay, sellBy);
  const sellsHere = Math.min(units, hereRoom);
  const leftover = units - sellsHere;

  // Room at the other sharing shops, most first; a pooled unit has leadDays less to sell.
  const rooms = others
    .filter((o) => o.sharing && o.shopId !== shop.shopId)
    .map((o) => ({ shopId: o.shopId, name: o.name, units: room(o.stock, o.ratePerDay, sellBy - input.leadDays) }))
    .filter((o) => o.units > 0)
    .sort((a, b) => b.units - a.units || a.name.localeCompare(b.name));

  const pool: PoolShare[] = [];
  let left = leftover;
  for (const r of rooms) {
    if (left <= 0) break;
    const take = Math.min(left, r.units);
    pool.push({ shopId: r.shopId, name: r.name, units: take });
    left -= take;
  }
  const stillExpire = left;
  const totalRoom = hereRoom + rooms.reduce((s, r) => s + r.units, 0);
  const bestTimes = perScheme > 0 ? Math.min(99, Math.floor(totalRoom / perScheme)) : 0;

  const verdict: Verdict = units === 0 ? "skip" : leftover === 0 ? "take" : stillExpire === 0 ? "pool" : "skip";
  return { verdict, units, freeUnits, sellsHere, leftover, pool, stillExpire, bestTimes, coverDays };
}
