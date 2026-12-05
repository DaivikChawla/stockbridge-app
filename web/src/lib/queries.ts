"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { api, idempotencyKey, unwrap } from "@/lib/api/client";
import { sessionStore } from "@/lib/auth";
import { qk } from "@/lib/live/invalidate";
import { routeStore } from "@/lib/prefs";

/** The route on screen: the saved choice if this user can still see it, else their first route. */
export function useRouteId(): string | null {
  const session = sessionStore.use();
  const saved = routeStore.use();
  const routes = session?.me.routes ?? [];
  return routes.find((r) => r.id === saved)?.id ?? routes[0]?.id ?? null;
}

export function useRoute(routeId: string | null) {
  return useQuery({
    queryKey: qk.route(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () => unwrap(await api.GET("/v1/routes/{route_id}", { params: { path: { route_id: routeId! } } })),
    staleTime: 5 * 60_000,
  });
}

/** Today's delivery plan for the route (none before the first commit: 404 means "no plan yet", not an error). */
export function useRoutePlan(routeId: string | null) {
  return useQuery({
    queryKey: ["route-plan", routeId ?? ""],
    enabled: !!routeId,
    retry: false,
    queryFn: async () => {
      const r = await api.GET("/v1/routes/{route_id}/plan", { params: { path: { route_id: routeId! } } });
      return r.response.status === 404 ? null : unwrap(r);
    },
  });
}

/** The distributor's people (admin only): names for ids such as the plan's driver. */
export function useUsers(enabled: boolean) {
  return useQuery({
    queryKey: ["users"],
    enabled,
    staleTime: 5 * 60_000,
    queryFn: async () => unwrap(await api.GET("/v1/users")),
  });
}

export function useShops(routeId: string | null) {
  return useQuery({
    queryKey: qk.shops(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () => unwrap(await api.GET("/v1/shops", { params: { query: { route_id: routeId! } } })),
  });
}

export function useTwin(routeId: string | null) {
  return useQuery({
    queryKey: qk.twin(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () => unwrap(await api.GET("/v1/routes/{route_id}/twin", { params: { path: { route_id: routeId! } } })),
  });
}

export function useMoves(routeId: string | null) {
  return useQuery({
    queryKey: qk.moves(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () =>
      unwrap(await api.GET("/v1/routes/{route_id}/moves", { params: { path: { route_id: routeId! } } })).items,
  });
}

export function useCycles(routeId: string | null) {
  return useQuery({
    queryKey: qk.cycles(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () =>
      unwrap(
        await api.GET("/v1/routes/{route_id}/agent-cycles", {
          params: { path: { route_id: routeId! }, query: { limit: 5 } },
        }),
      ).items,
  });
}

export function useCycle(cycleId: string | undefined) {
  return useQuery({
    queryKey: qk.cycle(cycleId ?? ""),
    enabled: !!cycleId,
    queryFn: async () =>
      unwrap(await api.GET("/v1/agent-cycles/{cycle_id}", { params: { path: { cycle_id: cycleId! } } })),
  });
}

export function useCatalogue() {
  return useQuery({
    queryKey: qk.catalogue,
    queryFn: async () => unwrap(await api.GET("/v1/catalogue", {})),
    staleTime: 60 * 60_000,
  });
}

/** POST a new agent cycle; the worker picks it up and progress arrives as live `agent.*` events. */
export function useRunAgent(routeId: string | null) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () =>
      unwrap(
        await api.POST("/v1/routes/{route_id}/agent-cycles", {
          params: { path: { route_id: routeId! }, header: { "Idempotency-Key": idempotencyKey() } },
        }),
      ),
    onSuccess: () => qc.invalidateQueries({ queryKey: qk.cycles(routeId ?? "") }),
  });
}

/** One document draft (the claim slip shows its own number and amount). */
export function useDocument(documentId: string | null) {
  return useQuery({
    queryKey: ["document", documentId ?? ""],
    enabled: !!documentId,
    queryFn: async () =>
      unwrap(await api.GET("/v1/documents/{document_id}", { params: { path: { document_id: documentId! } } })),
    staleTime: 60_000,
  });
}

/**
 * Demo mode only: answer for an owner from the dashboard (**Simulated**; recorded as the admin's answer, never the
 * owner's). Progress then arrives as live events like any answer.
 */
export function useSimulateAnswer() {
  const qc = useQueryClient();
  return useMutation({
    // `key`: one per attempted answer, reused on retry, so a lost response replays instead of conflicting.
    mutationFn: async ({ requestId, acceptedQty, key }: { requestId: string; acceptedQty: number; key: string }) =>
      unwrap(
        await api.POST("/v1/demo/requests/{request_id}/answer", {
          params: { path: { request_id: requestId }, header: { "Idempotency-Key": key } },
          body: { accepted_qty: acceptedQty },
        }),
      ),
    onSettled: () => {
      for (const key of [["cycle"], ["cycles"], ["moves"], ["twin"]]) void qc.invalidateQueries({ queryKey: key });
    },
  });
}
