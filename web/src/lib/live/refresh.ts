import type { Query, QueryClient } from "@tanstack/react-query";

import { ApiError } from "@/lib/api/client";

import type { Invalidation } from "./invalidate";

/** One burst of events (a planning round writes a dozen at once) becomes one refetch per query. */
const BURST_MS = 120;

const firstRead = (q: Query) => q.state.data === undefined && q.state.fetchStatus === "fetching";

/** Worth trying again by itself: the network or the server failed, not "you may not" or "there is none". */
export const healable = (error: unknown) => !(error instanceof ApiError && error.status < 500);

/**
 * Refetches what live events made stale. TanStack's `invalidateQueries` restarts a running fetch only when the query
 * already has data; a first read in flight would finish with the state from before the event and count as fresh
 * (the book stuck on "starting" after Run agent). So first reads are cancelled before the invalidation.
 */
export function createRefresher(qc: QueryClient, burstMs = BURST_MS) {
  let all = false;
  let keys = new Map<string, readonly string[]>();
  let timer: ReturnType<typeof setTimeout> | undefined;

  const flush = async () => {
    const wanted: (readonly string[] | undefined)[] = all ? [undefined] : [...keys.values()];
    timer = undefined;
    all = false;
    keys = new Map();
    await Promise.all(
      wanted.map(async (queryKey) => {
        await qc.cancelQueries({ queryKey, predicate: firstRead });
        await qc.invalidateQueries({ queryKey, refetchType: "active" });
      }),
    );
  };

  return {
    stale(what: Invalidation) {
      if (what === "all") all = true;
      else for (const k of what) keys.set(JSON.stringify(k), k);
      if (what !== "all" && what.length === 0) return;
      timer ??= setTimeout(() => void flush(), burstMs);
    },
    /** Try failed reads again (each server ping): nobody should have to press Try again after a short drop. */
    heal() {
      void qc.refetchQueries({
        type: "active",
        predicate: (q) => q.state.status === "error" && q.state.fetchStatus === "idle" && healable(q.state.error),
      });
    },
    stop() {
      clearTimeout(timer);
    },
  };
}
