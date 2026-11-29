import { describe, expect, it } from "vitest";

import { rupees, shortDate, toE164 } from "./format";

describe("format", () => {
  it("money in rupees with Indian grouping", () => {
    expect(rupees(501800)).toBe("₹5,018");
    expect(rupees(12345600)).toBe("₹1,23,456");
    expect(rupees(501800, "hi")).toContain("5,018");
  });

  it("calendar days don't shift with the time zone", () => {
    expect(shortDate("2026-12-02")).toBe("2 Dec");
  });

  it("phone numbers", () => {
    expect(toE164("90000 00001")).toBe("+919000000001");
    expect(toE164("+91 9000000001")).toBe("+919000000001");
    expect(toE164("12345")).toBeNull();
  });
});
