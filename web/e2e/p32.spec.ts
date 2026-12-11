import { expect, test, type Page } from "@playwright/test";

/**
 * Task 32 (QA): the live edge cases that could stall the demo on the dashboard. It WRITES (demo reset, a cycle), so it
 * runs only against an API on a throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p32.spec.ts
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "default" });

const ADMIN = "+919000000001";
const ACCOUNTANT = "+919000000002";
const SHOTS = "../docs/screens/p32";

async function session(page: Page, phone: string): Promise<string> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  return s.token as string;
}

const live = (page: Page) =>
  expect(page.getByRole("status").filter({ hasText: "Live" })).toBeVisible({ timeout: 20_000 });

test("Run agent: a first read of the new cycle that comes back late never leaves the book on 'starting'", async ({ page }) => {
  const token = await session(page, ADMIN);
  const reset = await page.request.post("/api/v1/demo/reset", { headers: { Authorization: `Bearer ${token}` } });
  expect(reset.ok()).toBeTruthy();
  // The first read of the cycle is answered by the server at once (before the plan) and reaches the browser after
  // every event of round 1: what a slow uplink does.
  let held = false;
  let gets = 0;
  await page.route(/\/api\/v1\/agent-cycles\/[^/]+$/, async (route) => {
    gets += 1;
    if (held) return route.continue();
    held = true;
    const response = await route.fetch();
    await new Promise((r) => setTimeout(r, 4_000));
    await route.fulfill({ response }).catch(() => {}); // the page may have dropped this read already
  });
  await page.goto("/agent");
  await live(page);
  await page.getByRole("button", { name: "Run agent" }).click();
  await expect(page.getByRole("status").filter({ hasText: /Waiting for \d+ owners? to answer/ })).toBeVisible({
    timeout: 12_000,
  });
  await expect(page.getByRole("button", { name: /Bread 400 g/ })).toBeVisible(); // the refusal, beat 1:10
  await page.waitForTimeout(1_000);
  console.log(`reads of the cycle in round 1: ${gets}`);
  expect(gets).toBeLessThan(10); // one burst of events is a few reads, not one per event
});

test("a failed background read keeps the page on screen and heals by itself", async ({ page }) => {
  test.setTimeout(90_000);
  await session(page, ADMIN);
  await page.goto("/twin");
  await live(page);
  await expect(page.getByRole("table")).toBeVisible();
  let down = true;
  let failed = 0;
  await page.route(/\/api\/v1\/routes\/[^/]+\/twin$/, (route) => {
    if (!down) return route.continue();
    failed += 1;
    return route.abort();
  });
  // A sale makes the twin stale while its read fails.
  const owner = await (await page.request.post("/api/v1/auth/otp/verify", { data: { phone: "+919000000101", code: "123456" } })).json();
  const sale = await page.request.post("/api/v1/sales", {
    headers: { Authorization: `Bearer ${owner.token}`, "Idempotency-Key": crypto.randomUUID() },
    data: {
      shop_id: owner.me.shops[0].id,
      items: [{ item_id: "parle_g_10", qty: 1 }],
      payment_source: "cash",
      owner_confirmed: true,
      client_created_at: new Date().toISOString(),
    },
  });
  expect(sale.ok(), await sale.text()).toBeTruthy();
  await expect.poll(() => failed, { timeout: 20_000 }).toBeGreaterThanOrEqual(3); // every retry used up
  await page.waitForTimeout(1_000);
  await expect(page.getByRole("table")).toBeVisible();
  await expect(page.getByText("Couldn't reach the server")).toHaveCount(0);
  down = false;
  const ok = page.waitForResponse((r) => /\/twin$/.test(r.url()) && r.ok(), { timeout: 20_000 });
  await ok; // nobody pressed anything
});

test("the live socket's host swallows packets: the page goes live on the fallback within seconds", async ({ page }) => {
  test.setTimeout(90_000);
  await session(page, ADMIN);
  // A socket that never opens, never errors and never closes (a venue firewall dropping packets).
  await page.addInitScript(() => {
    class Silent extends EventTarget {
      onopen = null;
      onclose = null;
      onmessage = null;
      onerror = null;
      readyState = 0;
      send() {}
      close() {}
    }
    (window as unknown as { WebSocket: unknown }).WebSocket = Silent;
  });
  await page.goto("/twin");
  await expect(page.getByRole("status").filter({ hasText: "Live" })).toBeVisible({ timeout: 30_000 });
});

test("closing the shop drawer puts the keyboard back where it was", async ({ page }) => {
  await session(page, ADMIN);
  await page.goto("/twin");
  const open = page.getByRole("button", { name: "Open Sri Sai Super Mart" });
  await open.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("dialog")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(open).toBeFocused();
});

test("the accountant's overview doesn't say the agent never ran", async ({ page }) => {
  // Needs a run on the route, whatever ran before this test.
  const admin = await (await page.request.post("/api/v1/auth/otp/verify", { data: { phone: ADMIN, code: "123456" } })).json();
  const headers = { Authorization: `Bearer ${admin.token}` };
  expect((await page.request.post("/api/v1/demo/reset", { headers })).ok()).toBeTruthy();
  const run = await page.request.post(`/api/v1/routes/${admin.me.routes[0].id}/agent-cycles`, { headers });
  expect(run.ok(), await run.text()).toBeTruthy();
  await session(page, ACCOUNTANT);
  await page.goto("/overview");
  await expect(page.getByText(/^Last run/)).toBeVisible({ timeout: 15_000 });
  await expect(page.getByText("The agent hasn't run on this route yet.", { exact: false })).toHaveCount(0);
  await expect(page.getByText("The trace quotes shops' selling rates", { exact: false })).toBeVisible();
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: 900 });
      await page.waitForTimeout(600);
      await page.screenshot({ path: `${SHOTS}/overview-accountant-${width}-${scheme}.png`, fullPage: true });
    }
  }
});

test("the live socket opens at NEXT_PUBLIC_WS_URL, and a sale shows without a reload", async ({ page }) => {
  await session(page, ADMIN);
  const opened = page.waitForEvent("websocket");
  await page.goto("/twin");
  expect((await opened).url()).toMatch(/\/v1\/ws\/route\//);
  await live(page);
  const owner = await (await page.request.post("/api/v1/auth/otp/verify", { data: { phone: "+919000000101", code: "123456" } })).json();
  const sale = await page.request.post("/api/v1/sales", {
    headers: { Authorization: `Bearer ${owner.token}`, "Idempotency-Key": crypto.randomUUID() },
    data: {
      shop_id: owner.me.shops[0].id,
      items: [{ item_id: "parle_g_10", qty: 2 }],
      payment_source: "cash",
      owner_confirmed: true,
      client_created_at: new Date().toISOString(),
    },
  });
  expect(sale.ok(), await sale.text()).toBeTruthy();
  const line = page.getByText(/Sri Sai Super Mart sold 2 Parle-G/);
  await expect(line).toBeVisible({ timeout: 5_000 });
  // A demo reset starts a new story: the last run's sale line goes.
  const admin = await page.evaluate(() => JSON.parse(localStorage.getItem("sb.session")!).token as string);
  expect((await page.request.post("/api/v1/demo/reset", { headers: { Authorization: `Bearer ${admin}` } })).ok()).toBeTruthy();
  await expect(line).toHaveCount(0);
});

test("the delivery page warns when the plan itself can't be read again, and the stops stay", async ({ page }) => {
  test.setTimeout(120_000);
  const admin = await (await page.request.post("/api/v1/auth/otp/verify", { data: { phone: ADMIN, code: "123456" } })).json();
  const routeId = admin.me.routes[0].id as string;
  const post = (url: string, data?: object) =>
    page.request.post(url, {
      headers: { Authorization: `Bearer ${admin.token}`, "Idempotency-Key": crypto.randomUUID() },
      data,
    });
  // A van day: one settled cycle, every offer answered yes (Simulated).
  expect((await post("/api/v1/demo/reset")).ok()).toBeTruthy();
  const cycle = (await (await post(`/api/v1/routes/${routeId}/agent-cycles`)).json()).id as string;
  await expect
    .poll(
      async () => {
        const c = await (
          await page.request.get(`/api/v1/agent-cycles/${cycle}`, { headers: { Authorization: `Bearer ${admin.token}` } })
        ).json();
        for (const r of c.requests.filter((x: { status: string }) => x.status === "pending"))
          await post(`/api/v1/demo/requests/${r.id}/answer`, { accepted_qty: r.qty });
        return c.status;
      },
      { timeout: 60_000 },
    )
    .toBe("done");

  await session(page, ADMIN);
  await page.goto("/delivery");
  await live(page);
  const stops = page.getByRole("heading", { name: "Stops in order" });
  const warning = page.getByText("Couldn't reach the server");
  await expect(stops).toBeVisible();
  await expect(warning).toHaveCount(0);
  let down = true;
  await page.route(/\/api\/v1\/routes\/[^/]+\/plan(\?.*)?$/, (route) => (down ? route.abort() : route.continue()));
  // The driver reports a closed shop, so the page reads the plan again, and that read fails.
  const plan = await (
    await page.request.get(`/api/v1/routes/${routeId}/plan`, { headers: { Authorization: `Bearer ${admin.token}` } })
  ).json();
  expect((await post(`/api/v1/stops/${plan.stops[0].id}/fail`, { reason: "shop_closed" })).ok()).toBeTruthy();
  await expect(warning).toBeVisible({ timeout: 30_000 });
  await expect(stops).toBeVisible(); // the last plan read stays on screen, under the warning
  down = false;
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(warning).toHaveCount(0, { timeout: 15_000 });
});
