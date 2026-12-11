/**
 * Pure views over GET /v1/routes/{id}/twin (ADR-019). The server decides what is at risk (twin.py, the same code
 * the agent plans with); this file only groups and ranks it for the screens. Unit-tested in twin.test.ts.
 */
import type { AgentCycleDetail, MoveOut, RouteTwinOut, TwinCell, TwinLot, TwinShop } from "@/lib/api/types";

/** What a lot or a shop looks like on the screens. Each one has an icon, a word and a container colour. */
export type LotState = "expired" | "claim" | "wont_sell" | "running_out" | "ok" | "stock";

/** Units that will expire on this shelf: the unsold ones, less those an approved move already takes (twin.py at_risk). */
export const unsoldOf = (l: Pick<TwinLot, "unsold_before_expiry" | "reserved_qty">) =>
  Math.max(0, (l.unsold_before_expiry ?? 0) - l.reserved_qty);

/** Higher is worse. A shop's pin shows its worst lot. */
const SEVERITY: Record<LotState, number> = { stock: 0, ok: 1, running_out: 2, wont_sell: 3, claim: 4, expired: 5 };

export function lotState(lot: TwinLot, cell: TwinCell | undefined, ratesShown: boolean): LotState {
  if (lot.risk === "expired") return "expired";
  if (lot.risk === "claim") return "claim";
  if (lot.risk === "take_back" || lot.risk === "clearance") return "wont_sell";
  if (!ratesShown) return "stock";
  return cell?.running_out ? "running_out" : "ok";
}

export function worst(states: LotState[]): LotState | null {
  return states.reduce<LotState | null>((w, s) => (w === null || SEVERITY[s] > SEVERITY[w] ? s : w), null);
}

export type GridItem = { id: string; name: string };
export type GridCell = { cell?: TwinCell; lots: TwinLot[]; state: LotState | null };
export type Grid = {
  shops: TwinShop[];
  items: GridItem[];
  at: (shopId: string, itemId: string) => GridCell | undefined;
  shopState: (shopId: string) => LotState | null;
};

const key = (shopId: string, itemId: string) => `${shopId}|${itemId}`;

/**
 * Shops (sharing first, then by name) × items (any item stocked or sold on the route). A cell holds that shop's
 * lots of the item by expiry; a sold-out item that still sells is a cell with no lots (running out).
 */
export function buildGrid(twin: RouteTwinOut, names: Record<string, string> = {}): Grid {
  const cells = new Map<string, GridCell>();
  const itemNames = new Map<string, string>();
  for (const c of twin.cells) cells.set(key(c.shop_id, c.item_id), { cell: c, lots: [], state: null });
  for (const lot of twin.lots) {
    const k = key(lot.shop_id, lot.item_id);
    const g = cells.get(k) ?? { lots: [], state: null };
    g.lots.push(lot);
    cells.set(k, g);
    itemNames.set(lot.item_id, `${lot.item_name} ${lot.pack}`);
  }
  const byShop = new Map<string, LotState[]>();
  for (const [k, g] of cells) {
    g.lots.sort((a, b) => a.days_to_expiry - b.days_to_expiry);
    const states = g.lots.map((l) => lotState(l, g.cell, twin.rates_shown));
    if (g.lots.length === 0 && g.cell?.running_out) states.push("running_out");
    g.state = worst(states);
    const shopId = k.split("|")[0];
    byShop.set(shopId, [...(byShop.get(shopId) ?? []), ...states]);
  }
  for (const c of twin.cells) if (!itemNames.has(c.item_id)) itemNames.set(c.item_id, names[c.item_id] ?? c.item_id);

  const shops = [...twin.shops].sort((a, b) => Number(b.sharing) - Number(a.sharing) || a.name.localeCompare(b.name));
  // Items that need attention come first (worst state across shops), then by name.
  const itemRank = new Map<string, number>();
  for (const [k, g] of cells) {
    const itemId = k.split("|")[1];
    itemRank.set(itemId, Math.max(itemRank.get(itemId) ?? 0, g.state && g.state !== "ok" && g.state !== "stock" ? SEVERITY[g.state] : 0));
  }
  const items = [...itemNames]
    .map(([id, name]) => ({ id, name }))
    .sort((a, b) => (itemRank.get(b.id) ?? 0) - (itemRank.get(a.id) ?? 0) || a.name.localeCompare(b.name));
  return {
    shops,
    items,
    at: (shopId, itemId) => cells.get(key(shopId, itemId)),
    shopState: (shopId) => worst(byShop.get(shopId) ?? []),
  };
}

/** Units sold per day for the sparkline: the last `days` IST days ending on the route's day, zeros filled. */
export function dailySeries(twin: RouteTwinOut, shopId: string, itemId: string, days = 14) {
  const end = new Date(`${twin.today}T00:00:00Z`);
  const byDay = new Map(
    twin.daily.filter((d) => d.shop_id === shopId && d.item_id === itemId).map((d) => [d.day, d.qty]),
  );
  return Array.from({ length: days }, (_, i) => {
    const d = new Date(end);
    d.setUTCDate(end.getUTCDate() - (days - 1 - i));
    const day = d.toISOString().slice(0, 10);
    return { day, qty: byDay.get(day) ?? 0, today: i === days - 1 };
  });
}

/** Moves that count as "moving": both owners said yes, or on the van, or delivered. */
const MOVING = new Set(["approved", "picked_up", "delivered"]);

export type Kpis = {
  atRiskPaise: number;
  atRiskLots: number;
  claimLots: number;
  movingUnits: number;
  movingMoves: number;
  /** What the receiving shops pay for the agreed moves (clearance moves at the clearance price). */
  agreedPaise: number;
  /** The part of agreedPaise that rests on Simulated yeses from the demo panel (AGENTS.md §5). */
  simulatedPaise: number;
  simulatedMoves: number;
  /** The van days counted: the route's today and the six days after it (ISO days). */
  window: [string, string];
  waiting: number;
  stockOuts: number;
  stockOutShops: string[];
};

/**
 * The route's coming week: its today and the six days after it (ISO days). Not Monday to Sunday: an agent run on a
 * Sunday plans for Tuesday's van, and a calendar week would count those moves as next week's.
 */
export function nextSevenDays(isoDay: string): [string, string] {
  const end = new Date(`${isoDay}T00:00:00Z`);
  end.setUTCDate(end.getUTCDate() + 6);
  return [isoDay, end.toISOString().slice(0, 10)];
}

export function kpis(twin: RouteTwinOut, moves: MoveOut[], cycle?: AgentCycleDetail | null): Kpis {
  const [from, to] = nextSevenDays(twin.today);
  const moving = moves.filter((m) => MOVING.has(m.status) && !!m.run_on && m.run_on >= from && m.run_on <= to);
  const names = new Map(twin.shops.map((s) => [s.shop_id, s.name]));
  const outs = twin.cells.filter((c) => c.running_out);
  return {
    atRiskPaise: twin.value_at_risk_paise,
    atRiskLots: twin.lots.filter((l) => l.risk).length,
    claimLots: twin.lots.filter((l) => l.risk === "claim").length,
    movingUnits: moving.reduce((n, m) => n + m.approved_qty, 0),
    movingMoves: moving.length,
    agreedPaise: moving.reduce((n, m) => n + m.approved_qty * m.unit_price_paise, 0),
    simulatedPaise: moving.filter((m) => m.simulated).reduce((n, m) => n + m.approved_qty * m.unit_price_paise, 0),
    simulatedMoves: moving.filter((m) => m.simulated).length,
    window: [from, to],
    waiting: (cycle?.requests ?? []).filter((r) => (r as { status?: string }).status === "pending").length,
    stockOuts: outs.length,
    stockOutShops: [...new Set(outs.map((c) => names.get(c.shop_id) ?? ""))].filter(Boolean),
  };
}
