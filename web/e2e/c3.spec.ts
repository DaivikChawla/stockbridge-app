import { expect, test, type APIRequestContext, type Page } from "@playwright/test";

/**
 * Task c3: a failed stop is recorded at once, but its new van day waits for both owners (AGENTS.md §5). The delivery
 * view says "Waiting for owners", answers come in (here Simulated from the demo panel), and one No keeps the old
 * day. It WRITES (demo reset, a cycle, Simulated answers, a failed stop), so it runs only against an API on a
 * throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/c3.spec.ts
 * Screenshots land in docs/screens/c3/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "serial" });

const SHOTS = "../docs/screens/c3";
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

async function shots(page: Page, name: string, ready: () => Promise<void>, widths = [1440, 390]) {
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of widths) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto("/delivery");
      await ready();
      await page.screenshot({ path: `${SHOTS}/${name}-${width}-${scheme}.png`, fullPage: true });
    }
  }
}

test("a failed stop waits for both owners; one No keeps the old day", async ({ page }) => {
  test.setTimeout(180_000);
  const admin = await session(page, ADMIN);
  await simulatedCycle(page.request, admin.token, admin.routeId);
  const h = { Authorization: `Bearer ${admin.token}` };
  const plan = await (await page.request.get(`/api/v1/routes/${admin.routeId}/plan`, { headers: h })).json();

  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/delivery");
  await expect(page.getByRole("heading", { name: "Stops in order" })).toBeVisible({ timeout: 15_000 });
  const version = (await page.getByText(/van schedule #\d+/).textContent())?.match(/van schedule #(\d+)/)?.[1];
  expect(version).toBeTruthy();
  const sameVersion = new RegExp(`van schedule #${version}\\b`);

  // The first pick-up's shop is closed. The driver (here the admin, through the API) reports it.
  const stop = [...plan.stops].sort((a: { seq: number }, b: { seq: number }) => a.seq - b.seq)[0];
  const fail = await page.request.post(`/api/v1/stops/${stop.id}/fail`, {
    headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
    data: { reason: "shop_closed" },
  });
  expect(fail.ok()).toBeTruthy();
  const body = await fail.json();
  expect(body.awaiting_owners).toBe(true);
  expect(body.rescheduled_move_ids).toEqual([]);

  // Recorded at once, live: the exception, the waiting state, and the same plan version.
  await expect(page.getByRole("heading", { name: "Exceptions" })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText(/: Shop was closed, /)).toBeVisible();
  await expect(page.getByText(/^Waiting for owners: /)).toBeVisible({ timeout: 15_000 });
  await expect(page.getByText("Waiting for owners", { exact: true }).first()).toBeVisible();
  await expect(page.getByText(/van schedule #\d+/)).toHaveText(sameVersion);
  await shots(page, "delivery-waiting", async () => {
    await expect(page.getByText(/^Waiting for owners: /)).toBeVisible({ timeout: 15_000 });
  });

  // One move: the giver says yes (Simulated), still waiting; then the receiver says no, and that move stays.
  await page.emulateMedia({ colorScheme: "light" });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/delivery");
  const row = page.getByRole("listitem").filter({ has: page.getByRole("button", { name: /^Yes for / }) }).first();
  await expect(row).toBeVisible({ timeout: 15_000 });
  await row.getByRole("button", { name: /^Yes for / }).first().click();
  await expect(page.getByText(/: said yes/).first()).toBeVisible({ timeout: 15_000 });
  await expect(page.getByText(/^Waiting for owners: /)).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/delivery-one-yes-1440-light.png`, fullPage: true });
  await row.getByRole("button", { name: /^No for / }).first().click();
  await expect(page.getByText(/: said no/).first()).toBeVisible({ timeout: 15_000 });

  // The rest through the API (Simulated): the first still waiting gets two yeses, any other a no.
  const answer = (id: string, qty: number) =>
    page.request.post(`/api/v1/demo/requests/${id}/answer`, {
      headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
      data: { accepted_qty: qty },
    });
  type Change = { move_id: string; qty: number; state: string; answers: { request_id: string; status: string }[] };
  const now = (await (await page.request.get(`/api/v1/routes/${admin.routeId}/plan`, { headers: h })).json()) as {
    changes: Change[];
  };
  const open = now.changes.filter((c) => c.state === "waiting_owners");
  for (const [i, c] of open.entries()) {
    const asks = c.answers.filter((x) => x.status === "pending");
    // A no withdraws the other owner's question, so a decline answers one side only.
    for (const a of i === 0 ? asks : asks.slice(0, 1))
      expect((await answer(a.request_id, i === 0 ? c.qty : 0)).ok()).toBeTruthy();
  }
  const after = (await (await page.request.get(`/api/v1/routes/${admin.routeId}/plan`, { headers: h })).json()) as {
    changes: Change[];
  };
  expect(after.changes.some((c) => c.state === "declined")).toBe(true);
  expect(after.changes.every((c) => c.state !== "waiting_owners")).toBe(true);
  if (open.length) expect(after.changes.some((c) => c.state === "approved")).toBe(true);
  // After both yeses the old day is rebuilt too (task c4), so the moved move is listed on one day only.
  await shots(page, "delivery-decided", async () => {
    await expect(page.getByText(/ said no\. It stays on the /).first()).toBeVisible({ timeout: 15_000 });
    if (open.length) await expect(page.getByText(/van schedule #\d+/)).not.toHaveText(sameVersion);
    else await expect(page.getByText(/van schedule #\d+/)).toHaveText(sameVersion);
  });
});
