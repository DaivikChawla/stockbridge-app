"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { API_BASE, api, ApiError, idempotencyKey, unwrap } from "@/lib/api/client";
import type { ConsentStatus } from "@/lib/api/types";
import { currentToken, sessionStore } from "@/lib/auth";
import { parseStopFailure, type StopFailure } from "@/lib/delivery";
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
    queryKey: qk.plan(routeId ?? ""),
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

/** The newest recoveries on the route (failure drills, task 31): fallbacks, one-tap bills, late outbox sales. */
export function useRecoveries(routeId: string | null) {
  return useQuery({
    queryKey: qk.recoveries(routeId ?? ""),
    enabled: !!routeId,
    queryFn: async () =>
      unwrap(
        await api.GET("/v1/routes/{route_id}/recoveries", {
          params: { path: { route_id: routeId! }, query: { limit: 10 } },
        }),
      ).items,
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

/**
 * One cycle with its rounds, moves and offers. A failed stop's new-van-day questions (`reschedule`, task c3) hang off
 * a move's proposal but are not offers: they are left out here (the book, approvals and the simulate sheet count
 * offers only) and shown on the delivery view instead.
 */
export function useCycle(cycleId: string | undefined) {
  return useQuery({
    queryKey: qk.cycle(cycleId ?? ""),
    enabled: !!cycleId,
    queryFn: async () => {
      const c = unwrap(await api.GET("/v1/agent-cycles/{cycle_id}", { params: { path: { cycle_id: cycleId! } } }));
      return { ...c, requests: c.requests.filter((r) => r.kind !== "reschedule") };
    },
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
      for (const key of [["cycle"], ["cycles"], ["moves"], ["twin"], ["route-plan"], ["stop-failures"]])
        void qc.invalidateQueries({ queryKey: key });
    },
  });
}

/**
 * Demo mode only: put the demo route back to its start (**Simulated** demo data, `POST /v1/demo/reset`). Everyone on
 * the demo gets a `demo.reset` event too; this tab refetches everything at once.
 */
export function useResetDemo() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () =>
      unwrap(await api.POST("/v1/demo/reset", { params: { header: { "Idempotency-Key": idempotencyKey() } } })),
    onSuccess: () => qc.invalidateQueries(),
  });
}

// ---------------------------------------------------------------- prompt 29: documents, what-if, evals

/** Every draft the office can see, newest first (live: `document.drafted` makes it stale). */
export function useDocuments() {
  return useQuery({
    queryKey: ["documents"],
    queryFn: async () => unwrap(await api.GET("/v1/documents", { params: { query: { limit: 500 } } })).items,
  });
}

/** The accountant approves a draft for the (Simulated) Tally export. */
export function useApproveExport() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ documentId, key }: { documentId: string; key: string }) =>
      unwrap(
        await api.POST("/v1/documents/{document_id}/approve-export", {
          params: { path: { document_id: documentId }, header: { "Idempotency-Key": key } },
        }),
      ),
    onSettled: () => {
      void qc.invalidateQueries({ queryKey: ["documents"] });
      void qc.invalidateQueries({ queryKey: ["document"] });
    },
  });
}

/** A file from the API with the session's token (the PDF draft, the Tally CSV), as a blob URL. */
export async function fetchFile(path: string): Promise<{ url: string; name: string }> {
  const token = currentToken();
  const r = await fetch(`${API_BASE}${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  if (!r.ok) {
    const body = (await r.json().catch(() => ({}))) as { code?: string; title?: string };
    throw new ApiError(r.status, body.code ?? "file", body.title ?? r.statusText);
  }
  const name = /filename="([^"]+)"/.exec(r.headers.get("Content-Disposition") ?? "")?.[1] ?? "download";
  return { url: URL.createObjectURL(await r.blob()), name };
}

export type Scenario = { demand_pct: number; delay_days: number; closed_shop_id: string | null };

/** The what-if dry run (admin only; writes nothing). The last result stays on screen while a new one loads. */
export function useWhatIf(routeId: string | null, scenario: Scenario, enabled: boolean) {
  return useQuery({
    queryKey: ["what-if", routeId ?? "", scenario],
    enabled: !!routeId && enabled,
    placeholderData: keepPreviousData,
    queryFn: async () =>
      unwrap(
        await api.POST("/v1/routes/{route_id}/what-if", { params: { path: { route_id: routeId! } }, body: scenario }),
      ),
  });
}

/** The committed eval results, exactly as `backend/evals/results/evals.json` holds them. */
export function useEvals() {
  return useQuery({
    queryKey: ["evals"],
    staleTime: 60 * 60_000,
    queryFn: async () => unwrap(await api.GET("/v1/evals", {})),
  });
}

/** The distributor and its twin policy (office roles). */
export function useDistributor() {
  return useQuery({
    queryKey: qk.distributor,
    staleTime: 5 * 60_000,
    queryFn: async () => unwrap(await api.GET("/v1/distributor")),
  });
}

/**
 * Each shop's consent on the route, as the distributor may see it: whether each kind is live and since when, nothing
 * more (admin only). One request per shop; a failed one fails the whole read, so a gap never shows as "Not given".
 */
export function useRouteConsents(routeId: string | null, shopIds: string[], enabled: boolean) {
  return useQuery({
    queryKey: [...qk.consents(routeId ?? ""), shopIds],
    enabled: !!routeId && enabled && shopIds.length > 0,
    // The signal lets a live consent.changed cancel a read that started before it (it would come back stale).
    queryFn: async ({ signal }) =>
      Object.fromEntries(
        await Promise.all(
          shopIds.map(async (id) => [
            id,
            unwrap(await api.GET("/v1/shops/{shop_id}/consent-status", { params: { path: { shop_id: id } }, signal })),
          ]),
        ),
      ) as Record<string, ConsentStatus[]>,
  });
}

export type { StopFailure };

/**
 * Stops the van could not finish on this route, from the `stop.failed` audit rows (admin and accountant). A failed
 * stop leaves the re-built plan, so the delivery view lists it here. Rows from before p30 carry no shop and are skipped.
 */
export function useStopFailures(routeId: string | null) {
  return useQuery({
    queryKey: ["stop-failures", routeId ?? ""],
    enabled: !!routeId,
    queryFn: async ({ signal }) => {
      const page = unwrap(
        await api.GET("/v1/audit-events", { params: { query: { action: "stop.failed", limit: 500 } }, signal }),
      );
      return page.items.flatMap((a): StopFailure[] => {
        const f = parseStopFailure(a, routeId);
        return f ? [f] : [];
      });
    },
  });
}
