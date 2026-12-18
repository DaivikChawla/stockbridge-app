import { describe, expect, it } from "vitest";

import { DEFAULTS, SAVED_PCT, savings, simulatedSavedPct, step } from "./savings";

describe("savings", () => {
  it("matches the deck's worked example: a ₹15 Cr distributor with 200 shops", () => {
    // MARKET.md section 9: fee ₹3.6 lakh; 1.5-3% expiry is ₹22.5-45 lakh; break-even at 8-16% of the loss.
    const low = savings({ ...DEFAULTS, expiryPct: 1.5 });
    expect(low.fee).toBe(360_000);
    expect(low.lossToday).toBe(2_250_000);
    expect(low.breakEvenPct).toBeCloseTo(16, 0);
    const high = savings({ ...DEFAULTS, expiryPct: 3 });
    expect(high.lossToday).toBe(4_500_000);
    expect(high.breakEvenPct).toBeCloseTo(8, 0);
  });

  it("works out saving, net and multiple", () => {
    const r = savings({ salesCr: 15, activeShops: 200, expiryPct: 1.5, savedPct: 50 });
    expect(r.saving).toBe(1_125_000);
    expect(r.net).toBe(765_000);
    expect(r.multiple).toBeCloseTo(3.125, 3);
  });

  it("shows when the fee does not pay: a ₹2.5 Cr distributor with 150 shops at 0.5% expiry", () => {
    const r = savings({ salesCr: 2.5, activeShops: 150, expiryPct: 0.5, savedPct: 50 });
    expect(r.net).toBeLessThan(0);
    expect(r.breakEvenPct).toBeGreaterThan(100);
  });

  it("has no break-even with no loss and no multiple with no fee", () => {
    expect(savings({ salesCr: 0, activeShops: 200, expiryPct: 1, savedPct: 50 }).breakEvenPct).toBe(Infinity);
    expect(savings({ salesCr: 15, activeShops: 0, expiryPct: 1, savedPct: 50 }).multiple).toBe(0);
  });
});

describe("simulatedSavedPct", () => {
  it("is the simulation's net saving as a share of its expiry loss", () => {
    // backend/evals/results/evals.json: net_saved 2,223,852 on expired_value_baseline 2,488,353.
    expect(simulatedSavedPct(2_223_852, 2_488_353)).toBeCloseTo(89.4, 1);
  });
  it("is null when a figure is missing", () => {
    expect(simulatedSavedPct(null, 1)).toBeNull();
    expect(simulatedSavedPct(1, 0)).toBeNull();
  });
});

describe("step", () => {
  it("moves along the list and stops at the ends", () => {
    expect(step(SAVED_PCT, 50, 1)).toBe(75);
    expect(step(SAVED_PCT, 10, -1)).toBe(10);
    expect(step(SAVED_PCT, 90, 1)).toBe(90);
  });
});
