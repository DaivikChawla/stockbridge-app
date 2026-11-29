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
