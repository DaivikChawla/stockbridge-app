import { QueryClient, QueryObserver } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api/client";

import { createRefresher } from "./refresh";

const tick = (ms = 20) => new Promise((r) => setTimeout(r, ms));
const stops: (() => void)[] = [];
afterEach(() => stops.splice(0).forEach((s) => s()));

function watch(qc: QueryClient, queryKey: string[], queryFn: () => Promise<unknown>) {
  const o = new QueryObserver(qc, { queryKey, queryFn, retry: false });
  stops.push(o.subscribe(() => {}));
}

describe("live refresher", () => {
  it("reads once more after a first read that started before the event, so its old answer never stays", async () => {
    const qc = new QueryClient();
    let release: (v: string) => void = () => {};
    const fn = vi
      .fn()
      .mockImplementationOnce(() => new Promise((r) => (release = r)))
      .mockResolvedValue("after the event");
    watch(qc, ["cycle", "c"], fn);
    createRefresher(qc, 1).stale([["cycle"]]);
    await tick();
    release("before the event");
    await tick();
    expect(qc.getQueryData(["cycle", "c"])).toBe("after the event");
    expect(fn).toHaveBeenCalledTimes(2);
  });

  it("steady events never starve a slow first read", async () => {
    const qc = new QueryClient();
    const fn = vi.fn().mockImplementation(() => tick(60).then(() => "data"));
    watch(qc, ["cycle", "c"], fn);
    const r = createRefresher(qc, 1);
    for (let i = 0; i < 5; i++) {
      r.stale([["cycle"]]);
      await tick(8);
    }
    expect(fn).toHaveBeenCalledTimes(1); // still the first one, not restarted
    await tick(150);
    expect(qc.getQueryData(["cycle", "c"])).toBe("data");
    expect(fn).toHaveBeenCalledTimes(2);
  });

  it("turns a burst of events into one refetch", async () => {
    const qc = new QueryClient();
    const fn = vi.fn().mockResolvedValue(1);
    watch(qc, ["cycle", "c"], fn);
    await tick();
    const r = createRefresher(qc, 5);
    for (let i = 0; i < 12; i++) r.stale([["cycle"], ["cycles", "r"]]);
    await tick(40);
    expect(fn).toHaveBeenCalledTimes(2);
  });

  it("heals a failed read, keeps its data meanwhile, and leaves a refusal alone", async () => {
    const qc = new QueryClient();
    const flaky = vi.fn().mockResolvedValueOnce("old").mockRejectedValueOnce(new TypeError("offline")).mockResolvedValue("new");
    const refused = vi.fn().mockRejectedValue(new ApiError(404, "not_found", "no"));
    watch(qc, ["twin"], flaky);
    watch(qc, ["requests"], refused);
    await tick();
    const r = createRefresher(qc, 1);
    r.stale([["twin"]]);
    await tick();
    expect(qc.getQueryState(["twin"])?.status).toBe("error");
    expect(qc.getQueryData(["twin"])).toBe("old");
    r.heal();
    await tick();
    expect(qc.getQueryData(["twin"])).toBe("new");
    expect(refused).toHaveBeenCalledTimes(1);
  });
});
