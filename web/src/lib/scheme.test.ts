import { describe, expect, it } from "vitest";

import { checkScheme, room, type SchemeInput, type ShopStock } from "./scheme";

const base: SchemeInput = { buy: 12, free: 1, times: 1, shelfLifeDays: 30, marginDays: 5, leadDays: 2 };
const shop = (over: Partial<ShopStock> = {}): ShopStock => ({ shopId: "a", name: "Sharma", stock: 0, ratePerDay: 1, sharing: true, ...over });

describe("room", () => {
  it("is what sells by then beyond the shelf", () => {
    expect(room(5, 1, 25)).toBe(20);
    expect(room(30, 1, 25)).toBe(0);
    expect(room(0, null, 25)).toBe(0);
    expect(room(0, 2, 0)).toBe(0);
  });
});

describe("checkScheme", () => {
  it("takes the scheme when the shop sells it all in time", () => {
    const r = checkScheme(base, shop({ stock: 5 }), []);
    expect(r).toMatchObject({ verdict: "take", units: 13, freeUnits: 1, sellsHere: 13, leftover: 0, stillExpire: 0 });
    expect(r.coverDays).toBe(18);
  });

  it("pools the extra on the van when one shop can't sell it in time", () => {
    const r = checkScheme({ ...base, times: 2 }, shop({ stock: 15 }), [
      shop({ shopId: "b", name: "Gupta", stock: 0, ratePerDay: 0.5 }),
      shop({ shopId: "c", name: "Verma", stock: 0, ratePerDay: 0.2 }),
    ]);
    // Here: 25 - 15 = 10 of 26 sell; 16 left. Gupta has room for floor(0.5 * 23) = 11, Verma for 4.
    expect(r.sellsHere).toBe(10);
    expect(r.leftover).toBe(16);
    expect(r.pool).toEqual([
      { shopId: "b", name: "Gupta", units: 11 },
      { shopId: "c", name: "Verma", units: 4 },
    ]);
    expect(r.stillExpire).toBe(1);
    expect(r.verdict).toBe("skip");
    expect(r.bestTimes).toBe(1); // 10 + 11 + 4 = 25 units of room: one scheme of 13 fits
  });

  it("calls it pool when the other shops have room for all of it", () => {
    const r = checkScheme(base, shop({ stock: 20 }), [shop({ shopId: "b", name: "Gupta", ratePerDay: 1 })]);
    expect(r).toMatchObject({ verdict: "pool", sellsHere: 5, leftover: 8, stillExpire: 0 });
    expect(r.pool).toEqual([{ shopId: "b", name: "Gupta", units: 8 }]);
  });

  it("never pools to a shop that doesn't share or to itself", () => {
    const r = checkScheme(base, shop({ stock: 25 }), [
      shop({ shopId: "a", name: "Sharma" }),
      shop({ shopId: "b", name: "Gupta", sharing: false, ratePerDay: 5 }),
    ]);
    expect(r.pool).toEqual([]);
    expect(r).toMatchObject({ verdict: "skip", stillExpire: 13, bestTimes: 0 });
  });

  it("says it can't tell without the shop's own sales", () => {
    expect(checkScheme(base, shop({ ratePerDay: null }), []).verdict).toBe("unknown");
  });

  it("skips when the item doesn't sell at all", () => {
    expect(checkScheme(base, shop({ ratePerDay: 0 }), []).verdict).toBe("skip");
  });
});
