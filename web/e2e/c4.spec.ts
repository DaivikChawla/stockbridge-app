import { expect, test, type APIRequestContext, type Page } from "@playwright/test";

/**
 * Task c4: the second stop of a move fails after the first one did. Its owners were already asked, so nothing new is
 * asked, and /delivery says "Waiting for owners" for it too, never "Nothing to move". It WRITES (demo reset, a cycle,
 * Simulated answers, two failed stops), so it runs only against an API on a throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/c4.spec.ts
 * Screenshots land in docs/screens/c4/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");

const SHOTS = "../docs/screens/c4";
const ADMIN = "+919000000001";

async function session(page: Page, phone: string): Promise<{ token: string; routeId: string }> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  return { token: s.token as string, routeId: s.me.routes[0].id as string };
}

/** A settled cycle whose every offer got a Simulated yes, through the API. */
async function simulatedCycle(req: APIRequestContext, token: string, routeId: string) {
  const h = { Authorization: `Bearer ${token}` };
  expect((await req.post("/api/v1/demo/reset", { headers: h })).ok()).toBeTruthy();
  const run = await req.post(`/api/v1/routes/${routeId}/agent-cycles`, {
    headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
  });
  expect(run.ok()).toBeTruthy();
  const cid = (await run.json()).id as string;
  for (let i = 0; i < 120; i++) {
    const c = await (await req.get(`/api/v1/agent-cycles/${cid}`, { headers: h })).json();
    if (c.status === "done" || c.status === "failed") return c;
    for (const r of c.requests.filter((x: { status: string }) => x.status === "pending")) {
      await req.post(`/api/v1/demo/requests/${r.id}/answer`, {
        headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
        data: { accepted_qty: r.qty },
      });
    }
    await new Promise((ok) => setTimeout(ok, 500));
  }
  throw new Error("cycle did not settle");
}

type Stop = { id: string; seq: number; action: string; items: { move_id?: string }[] };

test("the second leg of an asked move says the owners are already asked", async ({ page }) => {
  test.setTimeout(180_000);
  const admin = await session(page, ADMIN);
  await simulatedCycle(page.request, admin.token, admin.routeId);
  const h = { Authorization: `Bearer ${admin.token}` };
  const plan = await (await page.request.get(`/api/v1/routes/${admin.routeId}/plan`, { headers: h })).json();
  const stops = [...(plan.stops as Stop[])].sort((a, b) => a.seq - b.seq);

  const fail = (id: string) =>
    page.request.post(`/api/v1/stops/${id}/fail`, {
      headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
      data: { reason: "shop_closed" },
    });

  // The first pick-up fails: its moves are asked about the next van.
  const first = await fail(stops[0].id);
  expect(first.ok()).toBeTruthy();
  const staged = new Set<string>((await first.json()).pending_move_ids);
  expect(staged.size).toBeGreaterThan(0);

  // Then the drop of one of those moves fails too.
  const drop = stops.find((s) => s.action === "drop" && s.items.some((i) => i.move_id && staged.has(i.move_id)));
  test.skip(!drop, "no drop on this plan carries a staged move");
  const second = await fail(drop!.id);
  expect(second.ok()).toBeTruthy();
  const body = await second.json();
  expect(body.awaiting_owners).toBe(true);
  expect(body.pending_move_ids.some((m: string) => staged.has(m))).toBe(true);

  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto("/delivery");
      await expect(page.getByRole("heading", { name: "Exceptions" })).toBeVisible({ timeout: 30_000 });
      // Two failed stops, each waiting for the owners; neither says there is nothing to move.
      await expect(page.getByText(/: Shop was closed, /)).toHaveCount(2, { timeout: 15_000 });
      await expect(page.getByText(/^Waiting for owners: /)).toHaveCount(2, { timeout: 15_000 });
      await expect(page.getByText("Nothing to move")).toHaveCount(0);
      await page.screenshot({ path: `${SHOTS}/delivery-second-leg-${width}-${scheme}.png`, fullPage: true });
    }
  }
});
