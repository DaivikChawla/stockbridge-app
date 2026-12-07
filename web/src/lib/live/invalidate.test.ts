import { describe, expect, it } from "vitest";

import { invalidationsFor, qk } from "./invalidate";

describe("live invalidations", () => {
  it("a saved sale refreshes the twin and the what-if", () => {
    expect(invalidationsFor("sale.saved", "r")).toEqual([qk.twin("r"), ["what-if", "r"]]);
  });

  it("a cancelled move refreshes the documents (an exported one may now need a reversal)", () => {
    expect(invalidationsFor("move.updated", "r")).toContainEqual(["documents"]);
  });
  it("a new draft refreshes the documents", () => {
    expect(invalidationsFor("document.drafted", "r")).toContainEqual(["documents"]);
  });

  it("agent progress refreshes cycles and the open cycle", () => {
    expect(invalidationsFor("agent.step", "r")).toEqual([qk.cycles("r"), ["cycle"], qk.recoveries("r")]);
  });

  it("a committed move refreshes moves, the twin and the cycle", () => {
    expect(invalidationsFor("move.committed", "r")).toContainEqual(qk.moves("r"));
    expect(invalidationsFor("move.committed", "r")).toContainEqual(qk.twin("r"));
  });

  it("a new route version, a count or a failed stop refreshes the delivery plan", () => {
    for (const type of ["route.updated", "delivery.updated", "stop.confirmed", "move.updated"] as const)
      expect(invalidationsFor(type, "r"), type).toContainEqual(qk.plan("r"));
  });

  it("an owner's answer refreshes the delivery plan (a failed stop's new van day waits on it, task c3)", () => {
    for (const type of ["request.created", "request.answered", "request.updated"] as const) {
      expect(invalidationsFor(type, "r"), type).toContainEqual(qk.plan("r"));
      expect(invalidationsFor(type, "r"), type).toContainEqual(["stop-failures", "r"]);
    }
  });

  it("a consent change refreshes the consent records", () => {
    expect(invalidationsFor("consent.changed", "r")).toContainEqual(qk.consents("r"));
  });

  it("resync and demo reset refetch everything", () => {
    expect(invalidationsFor("resync", "r")).toBe("all");
    expect(invalidationsFor("demo.reset", "r")).toBe("all");
  });
});
