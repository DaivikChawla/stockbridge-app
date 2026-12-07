import { describe, expect, it } from "vitest";

import { askedMoves, failureLine, parseStopFailure, unitsInVan } from "./delivery";

const row = (detail: Record<string, unknown>) => ({ id: "a1", at: "2026-12-08T10:00:00Z", detail });
const base = { route_id: "r1", shop_id: "s1", run_on: "2026-12-08", reason: "shop_closed", next_visit_on: "2026-12-10" };

describe("stop failures on /delivery", () => {
  it("says the owners are asked when the other leg failed first (task c4)", () => {
    // The drop of a move whose pick-up already failed: nothing new staged, nothing cancelled.
    const f = parseStopFailure(row({ ...base, staged: [], waiting: ["m1"], rescheduled: [], cancelled: [] }), "r1");
    expect(f).not.toBeNull();
    expect(failureLine(f!)).toBe("asked");
    expect(askedMoves(f!)).toEqual(["m1"]);
  });

  it("joins staged and waiting moves once", () => {
    const f = parseStopFailure(row({ ...base, staged: ["m1", "m2"], waiting: ["m2", "m3"] }), "r1")!;
    expect(askedMoves(f)).toEqual(["m1", "m2", "m3"]);
  });

  it("keeps the older rows' lines", () => {
    const before = parseStopFailure(row({ ...base, rescheduled: ["m1"], cancelled: [] }), "r1")!;
    expect(before.waiting).toEqual([]);
    expect(failureLine(before)).toBe("moved");
    const none = parseStopFailure(row({ ...base, staged: [], cancelled: ["m9"] }), "r1")!;
    expect(failureLine(none)).toBe("cancelled");
    expect(none.cancelled).toBe(1);
  });

  it("skips other routes and rows without a shop", () => {
    expect(parseStopFailure(row({ ...base, route_id: "r2" }), "r1")).toBeNull();
    expect(parseStopFailure(row({ reason: "shop_closed", route_id: "r1" }), "r1")).toBeNull();
  });
});

describe("unitsInVan", () => {
  it("counts only moves picked up and not yet dropped", () => {
    expect(
      unitsInVan([
        { status: "picked_up", picked_qty: 12 },
        { status: "picked_up", picked_qty: 4 },
        { status: "delivered", picked_qty: 6 },
        { status: "discrepancy", picked_qty: 5 },
        { status: "approved", picked_qty: null },
      ]),
    ).toBe(16);
    expect(unitsInVan([])).toBe(0);
  });
});
