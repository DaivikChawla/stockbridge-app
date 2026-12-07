/** A stop the van could not finish, read from its `stop.failed` audit row (p30, c3, c4). Pure, unit-tested. */
export type StopFailure = {
  id: string;
  at: string;
  shopId: string;
  reason: string;
  runOn: string;
  nextVisitOn: string | null;
  /** Moves whose new van day waits for both owners (task c3). Older rows moved them at once: `rescheduled`. */
  staged: string[];
  /** Moves already asked about when this stop failed (the other stop of the move failed first, task c4). */
  waiting: string[];
  rescheduled: number;
  cancelled: number;
};

const ids = (v: unknown): string[] => (Array.isArray(v) ? v.map(String) : []);

/** One audit row as a failure on this route, or null (another route, or a row from before p30 with no shop). */
export function parseStopFailure(
  a: { id: string; at: string; detail: unknown },
  routeId: string | null,
): StopFailure | null {
  const d = (a.detail ?? {}) as Record<string, unknown>;
  if (d.route_id !== routeId || typeof d.shop_id !== "string" || typeof d.run_on !== "string") return null;
  return {
    id: a.id,
    at: a.at,
    shopId: d.shop_id,
    reason: String(d.reason ?? "other"),
    runOn: d.run_on,
    nextVisitOn: typeof d.next_visit_on === "string" ? d.next_visit_on : null,
    staged: ids(d.staged),
    waiting: ids(d.waiting),
    rescheduled: ids(d.rescheduled).length,
    cancelled: ids(d.cancelled).length,
  };
}

/** The moves whose new van day the owners were asked about for this failure: asked now, or asked before. */
export function askedMoves(f: StopFailure): string[] {
  return [...new Set([...f.staged, ...f.waiting])];
}

/**
 * Which line the Exceptions panel shows for a failure:
 * - `asked`: the owners were asked (now or when the other stop failed): "Waiting for owners", or how they answered;
 * - `moved`: a row from before c3, when the moves went to the next van at once;
 * - `cancelled`: only cancellations, or nothing to move at all.
 */
export function failureLine(f: StopFailure): "asked" | "moved" | "cancelled" {
  if (askedMoves(f).length) return "asked";
  if (f.nextVisitOn && f.rescheduled) return "moved";
  return "cancelled";
}

/**
 * Units in the van now (task 24): moves picked up and confirmed by the giver's owner, not yet dropped. A drop that
 * came up short is a discrepancy, shown on its own stop, so it is not counted here.
 */
export function unitsInVan(moves: { status: string; picked_qty?: number | null }[]): number {
  return moves.filter((m) => m.status === "picked_up").reduce((n, m) => n + (m.picked_qty ?? 0), 0);
}
