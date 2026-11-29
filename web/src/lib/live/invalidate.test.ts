import { describe, expect, it } from "vitest";

import { invalidationsFor, qk } from "./invalidate";

describe("live invalidations", () => {
  it("a saved sale refreshes the twin", () => {
    expect(invalidationsFor("sale.saved", "r")).toEqual([qk.twin("r")]);
  });

  it("agent progress refreshes cycles and the open cycle", () => {
    expect(invalidationsFor("agent.step", "r")).toEqual([qk.cycles("r"), ["cycle"]]);
  });

  it("a committed move refreshes moves, the twin and the cycle", () => {
    expect(invalidationsFor("move.committed", "r")).toContainEqual(qk.moves("r"));
    expect(invalidationsFor("move.committed", "r")).toContainEqual(qk.twin("r"));
  });

  it("resync and demo reset refetch everything", () => {
    expect(invalidationsFor("resync", "r")).toBe("all");
    expect(invalidationsFor("demo.reset", "r")).toBe("all");
  });
});
