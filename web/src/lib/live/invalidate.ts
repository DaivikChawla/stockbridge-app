import type { EventType } from "@/lib/api/types";

/** TanStack Query keys. One place, so the live hook and the screens agree. */
export const qk = {
  me: ["me"] as const,
  catalogue: ["catalogue"] as const,
  route: (id: string) => ["route", id] as const,
  shops: (routeId: string) => ["shops", routeId] as const,
  twin: (routeId: string) => ["twin", routeId] as const,
  cycles: (routeId: string) => ["cycles", routeId] as const,
  recoveries: (routeId: string) => ["recoveries", routeId] as const,
  cycle: (id: string) => ["cycle", id] as const,
  moves: (routeId: string) => ["moves", routeId] as const,
  plan: (routeId: string) => ["route-plan", routeId] as const,
  consents: (routeId: string) => ["consents", routeId] as const,
  distributor: ["distributor"] as const,
};

export type Invalidation = "all" | readonly (readonly string[])[];

/**
 * What a live event makes stale (ARCHITECTURE §5 event list). Pure, unit-tested. `resync` and `demo.reset` mean
 * "fetch everything again"; unknown types change nothing.
 */
export function invalidationsFor(type: EventType | "resync", routeId: string): Invalidation {
  switch (type) {
    case "resync":
    case "demo.reset":
      return "all";
    case "sale.saved":
    case "sale.updated":
    case "stock.changed":
    case "twin.updated":
      return [qk.twin(routeId), ["what-if", routeId]];
    case "consent.changed":
      return [qk.twin(routeId), ["what-if", routeId], qk.consents(routeId)];
    case "agent.cycle_started":
    case "agent.step":
      // A capture fallback, a one-tap bill or a late outbox sale is a recovery line too (task 31).
      return [qk.cycles(routeId), ["cycle"], qk.recoveries(routeId)];
    case "request.created":
    case "request.answered":
    case "request.updated":
      // A failed stop's new-van-day question (task c3) is a request too: the delivery view shows who is waiting.
      return [qk.cycles(routeId), ["cycle"], qk.plan(routeId), ["stop-failures", routeId]];
    case "document.drafted":
      return [qk.cycles(routeId), ["cycle"], ["documents"], ["document"]];
    case "move.committed":
    case "move.updated":
      // A move cancelled after export changes no document, but its exported drafts now need a reversal.
      // A reschedule (a failed stop) also changes the delivery plan.
      return [
        qk.moves(routeId),
        qk.twin(routeId),
        qk.cycles(routeId),
        ["cycle"],
        ["what-if", routeId],
        ["documents"],
        ["document"],
        qk.plan(routeId),
        ["stop-failures", routeId],
      ];
    case "route.updated":
    case "delivery.updated":
    case "stop.confirmed":
      return [qk.moves(routeId), qk.twin(routeId), qk.plan(routeId), ["documents"], ["stop-failures", routeId]];
    default:
      return [];
  }
}
