import { describe, expect, it } from "vitest";

import evals from "../../../backend/evals/results/evals.json";

import {
  addDays,
  dayStops,
  docStage,
  inGroup,
  lotsBy,
  metricByKey,
  metricParts,
  whatIfTotals,
  type DocumentOut,
  type EvalsOut,
  type WhatIfLot,
} from "./insights";

const lot = (o: Partial<WhatIfLot>): WhatIfLot =>
  ({
    lot_id: "l",
    shop_id: "s",
    shop_name: "Mahaveer Kirana",
    item_id: "i",
    item_name: "Good Day Cashew",
    pack: "75 g",
    batch_code: "GD-41",
    expiry_on: "2026-12-08",
    days_to_expiry: 3,
    unit_cost_paise: 2500,
    without_qty: 10,
    moved_qty: 6,
    approved_qty: 0,
    simulated_approved_qty: 0,
    claim_qty: 0,
    lost_qty: 4,
    receivers: [],
    ...o,
  }) as WhatIfLot;

describe("what-if ledger", () => {
  it("sums units and paise straight from the lots", () => {
    const t = whatIfTotals([lot({}), lot({ lot_id: "m", days_to_expiry: 9, unit_cost_paise: 1000, without_qty: 5, moved_qty: 0, claim_qty: 5, lost_qty: 0 })]);
    expect(t.units).toEqual({ without: 15, moved: 6, simulated: 0, claim: 5, lost: 4 });
    expect(t.paise).toEqual({ without: 30_000, moved: 15_000, simulated: 0, claim: 5_000, lost: 10_000 });
    expect(t.paise.moved + t.paise.claim + t.paise.lost).toBe(t.paise.without);
  });

  it("counts the part of the savings resting on a Simulated yes, so the page can label it", () => {
    const t = whatIfTotals([lot({ approved_qty: 4, simulated_approved_qty: 3 }), lot({ lot_id: "m", unit_cost_paise: 1000 })]);
    expect(t.units.simulated).toBe(3);
    expect(t.paise.simulated).toBe(7_500);
    expect(t.paise.simulated).toBeLessThanOrEqual(t.paise.moved);
  });

  it("filters by the day stepper and offers only days that change the page", () => {
    const lots = [lot({ days_to_expiry: 3 }), lot({ lot_id: "b", days_to_expiry: 9 }), lot({ lot_id: "c", days_to_expiry: 3 })];
    expect(lotsBy(lots, 3)).toHaveLength(2);
    expect(lotsBy(lots, null)).toHaveLength(3);
    expect(dayStops(lots)).toEqual([3, 9]);
    expect(dayStops([lot({ days_to_expiry: -2 })])).toEqual([0]);
  });

  it("adds calendar days", () => {
    expect(addDays("2026-12-30", 3)).toBe("2027-01-02");
  });
});

describe("documents", () => {
  const d = (type: DocumentOut["type"], status: DocumentOut["status"], reversal_needed = false) =>
    ({ type, status, reversal_needed }) as DocumentOut;
  it("groups moves and claims", () => {
    expect(inGroup(d("brand_claim", "draft"), "claims")).toBe(true);
    expect(inGroup(d("invoice", "draft"), "claims")).toBe(false);
    expect(inGroup(d("clearance_bill", "draft"), "moves")).toBe(true);
  });
  it("knows what the accountant can do", () => {
    expect(docStage(d("invoice", "revised"))).toBe("waiting");
    expect(docStage(d("invoice", "exported"))).toBe("exported");
    expect(docStage(d("invoice", "void"))).toBe("void");
    expect(docStage(d("invoice", "exported", true))).toBe("reversal");
  });
});

describe("evals", () => {
  const e = evals as unknown as EvalsOut;
  it("shows the committed figures exactly", () => {
    expect(metricParts(metricByKey(e, "expired_value_baseline")!)?.value).toBe("₹24,88,353");
    expect(metricParts(metricByKey(e, "expired_value_agent")!)?.value).toBe("₹93,709");
    expect(metricParts(metricByKey(e, "expired_value_change")!)?.value).toBe("-96.2%");
    expect(metricParts(metricByKey(e, "capture_item_f1_rules")!)?.value).toBe("0.949");
    expect(metricParts(metricByKey(e, "capture_llm_latency_p95")!)?.value).toBe("1,930.7");
  });
  it("never shows a number for a pending eval", () => {
    const speech = e.sections.find((s) => s.id === "speech")!;
    expect(speech.status).toBe("pending");
    expect(speech.metrics).toHaveLength(0);
    expect(metricParts({ key: "x", label: "x", value: null, unit: "ratio", source: "synthetic", n: null })).toBeNull();
  });
});
