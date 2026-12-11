import { describe, expect, it } from "vitest";

import type { MoveOut, RouteTwinOut } from "@/lib/api/types";

import { buildGrid, dailySeries, kpis, lotState, nextSevenDays, unsoldOf, worst } from "./twin";

const SRI_SAI = "s1";
const MANJUNATHA = "s2";
const RAGHAVENDRA = "s3";

function lot(p: Partial<RouteTwinOut["lots"][number]>): RouteTwinOut["lots"][number] {
  return {
    lot_id: crypto.randomUUID(),
    shop_id: SRI_SAI,
    item_id: "bread_400",
    item_name: "Bread",
    pack: "400 g",
    batch_code: "0712",
    expiry_on: "2026-11-29",
    days_to_expiry: 2,
    qty: 12,
    reserved_qty: 0,
    unsold_before_expiry: 0,
    risk: null,
    value_at_risk_paise: 0,
    ...p,
  };
}

/** A slice of the seed story (synthetic): Sri Sai's bread refused, Sri Sai's Good Day won't sell, Manjunatha running out. */
const twin: RouteTwinOut = {
  route_id: "r",
  today: "2026-11-27",
  policy: { return_window_days: 30, min_sell_days: 7, lead_days: 2, clearance_discount: 0.6, rate_window_days: 28, horizon_days: 90 },
  shops: [
    { shop_id: RAGHAVENDRA, name: "Raghavendra Stores", sharing: false },
    { shop_id: SRI_SAI, name: "Sri Sai Super Mart", sharing: true },
    { shop_id: MANJUNATHA, name: "Manjunatha Provisions", sharing: true },
  ],
  lots: [
    lot({ risk: "claim", unsold_before_expiry: 8, value_at_risk_paise: 27200 }),
    lot({ item_id: "goodday_20", item_name: "Good Day", pack: "₹20", batch_code: "G0418", days_to_expiry: 28, expiry_on: "2026-12-25", qty: 20, risk: "clearance", unsold_before_expiry: 13, value_at_risk_paise: 22100 }),
    lot({ shop_id: MANJUNATHA, item_id: "goodday_20", item_name: "Good Day", pack: "₹20", batch_code: "G0422", days_to_expiry: 43, qty: 3 }),
  ],
  cells: [
    { shop_id: SRI_SAI, item_id: "bread_400", stock: 12, rate_per_day: 2, days_of_cover: 6, running_out: false },
    { shop_id: SRI_SAI, item_id: "goodday_20", stock: 20, rate_per_day: 0.29, days_of_cover: 69, running_out: false },
    { shop_id: MANJUNATHA, item_id: "goodday_20", stock: 3, rate_per_day: 1.7, days_of_cover: 1.8, running_out: true },
    { shop_id: MANJUNATHA, item_id: "bread_400", stock: 0, rate_per_day: 3, days_of_cover: 0, running_out: true },
  ],
  daily: [
    { shop_id: SRI_SAI, item_id: "bread_400", day: "2026-11-27", qty: 3 },
    { shop_id: SRI_SAI, item_id: "bread_400", day: "2026-11-20", qty: 2 },
  ],
  value_at_risk_paise: 49300,
  rates_shown: true,
};

describe("lot states", () => {
  it("follows the server's risk first, then cover", () => {
    expect(lotState(twin.lots[0], twin.cells[0], true)).toBe("claim");
    expect(lotState(twin.lots[1], twin.cells[1], true)).toBe("wont_sell");
    expect(lotState(twin.lots[2], twin.cells[2], true)).toBe("running_out");
    expect(lotState(twin.lots[2], twin.cells[2], false)).toBe("stock");
  });

  it("ranks expired over claim over won't sell over running out", () => {
    expect(worst(["ok", "running_out", "wont_sell"])).toBe("wont_sell");
    expect(worst(["claim", "expired"])).toBe("expired");
    expect(worst([])).toBeNull();
  });
});

describe("grid", () => {
  const grid = buildGrid(twin, { bread_400: "Bread 400 g" });

  it("lists sharing shops first, then by name, and every item on the route", () => {
    expect(grid.shops.map((s) => s.name)).toEqual(["Manjunatha Provisions", "Sri Sai Super Mart", "Raghavendra Stores"]);
    expect(grid.items.map((i) => i.id).sort()).toEqual(["bread_400", "goodday_20"]);
  });

  it("shows a sold-out item that still sells as running out", () => {
    const g = grid.at(MANJUNATHA, "bread_400");
    expect(g?.lots).toHaveLength(0);
    expect(g?.state).toBe("running_out");
  });

  it("colours a shop by its worst lot", () => {
    expect(grid.shopState(SRI_SAI)).toBe("claim");
    expect(grid.shopState(MANJUNATHA)).toBe("running_out");
    expect(grid.shopState(RAGHAVENDRA)).toBeNull();
  });
});

describe("daily series", () => {
  it("fills 14 days ending on the route's day, today last", () => {
    const s = dailySeries(twin, SRI_SAI, "bread_400");
    expect(s).toHaveLength(14);
    expect(s[13]).toEqual({ day: "2026-11-27", qty: 3, today: true });
    expect(s[6]).toEqual({ day: "2026-11-20", qty: 2, today: false });
    expect(s[0].day).toBe("2026-11-14");
  });
});

describe("kpis", () => {
  it("counts the route's coming week from its today, across a month end", () => {
    expect(nextSevenDays("2026-11-27")).toEqual(["2026-11-27", "2026-12-03"]);
    expect(nextSevenDays("2026-12-06")).toEqual(["2026-12-06", "2026-12-12"]); // a Sunday: Tuesday's van counts
  });

  const move = (status: string, qty: number, run_on = "2026-11-28", simulated = false): MoveOut =>
    ({ status, approved_qty: qty, unit_price_paise: 24000, run_on, simulated }) as MoveOut;

  it("counts only agreed moves and names the shops running out", () => {
    const k = kpis(twin, [
      move("approved", 4),
      move("delivered", 2),
      move("proposed", 9),
      move("cancelled", 3),
      move("delivered", 5, "2026-11-26"), // yesterday: not in the coming week
      move("approved", 7, "2026-12-04"), // eight days out
    ]);
    expect(k.atRiskPaise).toBe(49300);
    expect(k.atRiskLots).toBe(2);
    expect(k.claimLots).toBe(1);
    expect(k.movingUnits).toBe(6);
    expect(k.movingMoves).toBe(2);
    expect(k.agreedPaise).toBe(6 * 24000);
    expect(k.simulatedPaise).toBe(0);
    expect(k.window).toEqual(["2026-11-27", "2026-12-03"]);
    expect(k.stockOuts).toBe(2);
    expect(k.stockOutShops).toEqual(["Manjunatha Provisions"]);
    expect(k.waiting).toBe(0);
  });

  it("keeps the rupees that rest on Simulated yeses apart", () => {
    const k = kpis(twin, [move("approved", 4, "2026-12-01", true), move("approved", 2), move("proposed", 9, "2026-12-01", true)]);
    expect(k.agreedPaise).toBe(6 * 24000);
    expect(k.simulatedPaise).toBe(4 * 24000);
    expect(k.simulatedMoves).toBe(1);
  });
});

it("units an approved move takes are not left to expire", () => {
  expect(unsoldOf({ unsold_before_expiry: 13, reserved_qty: 0 })).toBe(13);
  expect(unsoldOf({ unsold_before_expiry: 13, reserved_qty: 5 })).toBe(8);
  expect(unsoldOf({ unsold_before_expiry: 13, reserved_qty: 13 })).toBe(0);
  expect(unsoldOf({ unsold_before_expiry: null, reserved_qty: 2 })).toBe(0);
});
