import { afterEach, describe, expect, it, vi } from "vitest";

import { isLocale, LOCALES } from "./format";
import { createStore } from "./store";

function fakeStorage(saved: Record<string, string>) {
  vi.stubGlobal("window", {
    localStorage: {
      getItem: (k: string) => saved[k] ?? null,
      setItem: (k: string, v: string) => void (saved[k] = v),
      removeItem: (k: string) => void delete saved[k],
    },
  });
}

describe("store", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("languages are English and Hindi only (ADR-020)", () => {
    expect(LOCALES).toEqual(["en", "hi"]);
    expect(isLocale("pa")).toBe(false);
  });

  it("a language saved by an older build falls back to English", () => {
    fakeStorage({ "sb.locale": JSON.stringify("pa") });
    expect(createStore("en", "sb.locale", isLocale).get()).toBe("en");
  });

  it("a saved supported language is kept", () => {
    fakeStorage({ "sb.locale": JSON.stringify("hi") });
    expect(createStore("en", "sb.locale", isLocale).get()).toBe("hi");
  });

  it("stores without a guard read back what was saved", () => {
    fakeStorage({ "sb.route": JSON.stringify("r-1") });
    expect(createStore<string | null>(null, "sb.route").get()).toBe("r-1");
  });
});
