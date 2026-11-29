import { describe, expect, it } from "vitest";

import en from "../../messages/en.json";
import hi from "../../messages/hi.json";
import pa from "../../messages/pa.json";

type Tree = { [k: string]: string | Tree };

function flat(t: Tree, prefix = ""): Map<string, string> {
  const out = new Map<string, string>();
  for (const [k, v] of Object.entries(t)) {
    if (k === "_review") continue;
    const key = prefix ? `${prefix}.${k}` : k;
    if (typeof v === "string") out.set(key, v);
    else for (const [kk, vv] of flat(v, key)) out.set(kk, vv);
  }
  return out;
}

/** Argument names, not the text inside plural branches (`one {unit}`). */
const placeholders = (s: string) =>
  new Set([...s.matchAll(/(?<!(?:zero|one|two|few|many|other|=\d+)\s?)\{(\w+)[,}]/g)].map((m) => m[1]));

describe("messages", () => {
  const base = flat(en as Tree);
  for (const [name, msgs] of [["hi", hi], ["pa", pa]] as const) {
    it(`${name} has exactly the English keys and placeholders`, () => {
      const m = flat(msgs as Tree);
      expect([...m.keys()].sort()).toEqual([...base.keys()].sort());
      for (const [k, v] of base) expect(placeholders(m.get(k)!), k).toEqual(placeholders(v));
    });
    it(`${name} is marked for native review`, () => {
      expect((msgs as Tree)._review).toBeTruthy();
    });
  }

  it("has no em dashes in any language", () => {
    for (const m of [en, hi, pa]) for (const v of flat(m as Tree).values()) expect(v).not.toContain("—");
  });
});
