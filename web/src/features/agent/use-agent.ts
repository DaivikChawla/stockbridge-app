"use client";

import { useMemo } from "react";

import { sessionStore } from "@/lib/auth";
import { useCatalogue, useCycle, useCycles, useRouteId, useShops } from "@/lib/queries";

/** The route on screen, its latest agent cycle (live: agent events refetch it) and who may act on it. */
export function useLatestCycle() {
  const routeId = useRouteId();
  const session = sessionStore.use();
  const cycles = useCycles(routeId);
  const latest = cycles.data?.[0];
  const cycle = useCycle(latest?.id);
  const role = session?.me.user.role;
  return {
    routeId,
    cycles,
    latest,
    cycle,
    isAdmin: role === "distributor_admin",
    // The accountant gets no trace and no at-risk list (ADR-019): pages say so instead of showing zeros.
    isAccountant: role === "accountant",
    // Simulated OTP happens only in demo mode, and only the (synthetic) demo distributor's admin may answer for owners.
    demo: !!session?.simulated && role === "distributor_admin" && !!session?.me.distributor.synthetic,
    /** Retry whichever cycle query failed. */
    retry: () => Promise.all([cycles.refetch(), cycle.refetch()]),
    synthetic: !!session?.me.distributor.synthetic,
    distributor: session?.me.distributor.name ?? "",
  };
}

/** Shop and item names for ids in a cycle. Unknown ids show as they are, never as blanks. */
export function useNames(routeId: string | null) {
  const shops = useShops(routeId);
  const catalogue = useCatalogue();
  return useMemo(() => {
    const shop = new Map((shops.data ?? []).map((s) => [s.id, s.name]));
    const item = new Map((catalogue.data ?? []).map((c) => [c.id, `${c.name} ${c.pack}`]));
    return {
      ready: !!shops.data && !!catalogue.data,
      /** Failed with nothing to show. A failed refresh keeps the names on screen. */
      isError: shops.isLoadingError || catalogue.isLoadingError,
      retry: () => Promise.all([shops.refetch(), catalogue.refetch()]),
      shop: (id: string) => shop.get(id) ?? id.slice(0, 8),
      item: (id: string) => item.get(id) ?? id,
      count: shops.data?.length ?? 0,
    };
  }, [shops, catalogue]);
}
