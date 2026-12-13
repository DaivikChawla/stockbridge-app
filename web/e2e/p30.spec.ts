import { expect, test, type APIRequestContext, type Page } from "@playwright/test";

/**
 * Prompt 30: the v2 sign-in, the delivery view (with a failed stop and its live re-plan), Settings by role, the
 * overview's weekly figure (checked against a sum over /moves), keyboard focus and reduced motion, and the final
 * screenshots. It WRITES (demo reset, a cycle, Simulated answers, a failed stop), so it runs only against an API on a
 * throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p30.spec.ts
 * Screenshots land in docs/screens/p30/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "serial" });

const SHOTS = "../docs/screens/p30";
const ADMIN = "+919000000001";
const ACCOUNTANT = "+919000000002";
const WIDTHS = [1440, 1280, 390];
const SHELL_SETTINGS = "Settings"; // the gear button (messages shell.settings)

async function session(page: Page, phone: string): Promise<{ token: string; routeId: string }> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  return { token: s.token as string, routeId: s.me.routes[0].id as string };
}

/** A settled cycle whose every answer came from the demo panel (Simulated), through the API. */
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

async function shots(page: Page, name: string, path: string, ready: () => Promise<void>, widths = WIDTHS) {
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of widths) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto(path);
      await ready();
      await page.screenshot({ path: `${SHOTS}/${name}-${width}-${scheme}.png`, fullPage: true });
    }
  }
  await page.emulateMedia({ colorScheme: "light" });
}

let admin: { token: string; routeId: string };

test("sign-in: ruled paper, the slip, keyboard order and the share tags", async ({ page }) => {
  await page.goto("/login");
  await expect(page.getByRole("heading", { level: 1, name: "Sign in" })).toBeVisible();
  await expect(page.getByText("Simulated OTP")).toBeVisible();
  // The phone field has focus first; Tab goes to the button, never to something hidden.
  await expect(page.getByRole("textbox")).toBeFocused();
  await page.keyboard.press("Tab");
  await expect(page.getByRole("button", { name: "Send code" })).toBeFocused();
  // Share image and manifest from the st-bridge brand files.
  await expect(page.locator('meta[property="og:image"]')).toHaveAttribute("content", /opengraph-image/);
  await expect(page.locator('meta[name="twitter:image"]')).toHaveAttribute("content", /twitter-image/);
  await expect(page.locator('meta[name="twitter:card"]')).toHaveAttribute("content", "summary_large_image");
  await expect(page.locator('link[rel="manifest"]')).toHaveCount(1);
  const manifest = await (await page.request.get("/manifest.webmanifest")).json();
  expect(manifest.icons.map((i: { src: string }) => i.src)).toContain("/icons/maskable-512.png");
  await shots(page, "login", "/login", async () => {
    await expect(page.getByRole("heading", { level: 1, name: "Sign in" })).toBeVisible();
  });
});

test("overview: the weekly figure equals agreed moves in the next 7 days and says Simulated", async ({ page }) => {
  test.setTimeout(180_000);
  admin = await session(page, ADMIN);
  const cycle = await simulatedCycle(page.request, admin.token, admin.routeId);
  expect(cycle.status).toBe("done");
  const h = { Authorization: `Bearer ${admin.token}` };
  const twin = await (await page.request.get(`/api/v1/routes/${admin.routeId}/twin`, { headers: h })).json();
  const moves = (await (await page.request.get(`/api/v1/routes/${admin.routeId}/moves`, { headers: h })).json()).items;
  const end = new Date(`${twin.today}T00:00:00Z`);
  end.setUTCDate(end.getUTCDate() + 6);
  const to = end.toISOString().slice(0, 10);
  const agreed = moves.filter(
    (m: { status: string; run_on: string | null }) =>
      ["approved", "picked_up", "delivered"].includes(m.status) && !!m.run_on && m.run_on >= twin.today && m.run_on <= to,
  );
  const paise = agreed.reduce((n: number, m: { approved_qty: number; unit_price_paise: number }) => n + m.approved_qty * m.unit_price_paise, 0);
  expect(paise).toBeGreaterThan(0);
  expect(agreed.every((m: { simulated: boolean }) => m.simulated)).toBeTruthy();
  const rupees = `₹${new Intl.NumberFormat("en-IN", { maximumFractionDigits: 0 }).format(paise / 100)}`;

  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/overview");
  const kpi = page.getByRole("definition").filter({ hasText: rupees });
  await expect(kpi.first()).toBeVisible({ timeout: 15_000 });
  await expect(page.getByText("All of it rests on Simulated yeses")).toBeVisible();
  await shots(page, "overview", "/overview", async () => {
    await expect(page.getByText("All of it rests on Simulated yeses")).toBeVisible({ timeout: 15_000 });
  });
});

test("delivery: the next van's stops, a failed stop, and the live re-plan", async ({ page }) => {
  test.setTimeout(120_000);
  admin = await session(page, ADMIN);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/delivery");
  await expect(page.getByRole("heading", { level: 1, name: "Delivery" })).toBeVisible();
  await expect(page.getByText(/^Next van: /)).toBeVisible();
  await expect(page.getByRole("heading", { name: "Stops in order" })).toBeVisible();
  const before = await page.getByText(/van schedule #\d+/).textContent();
  await expect(page.getByRole("link", { name: / · (INV|CN|CLR)-/ }).first()).toBeVisible();

  // The last drop's shop is closed: the driver (here the admin, through the API) reports it. The page shows it
  // without a reload, and the plan stays as it is until both owners say yes to the new van day (task c3).
  const h = { Authorization: `Bearer ${admin.token}` };
  const plan = await (await page.request.get(`/api/v1/routes/${admin.routeId}/plan`, { headers: h })).json();
  const last = [...plan.stops].sort((a: { seq: number }, b: { seq: number }) => b.seq - a.seq)[0];
  const fail = await page.request.post(`/api/v1/stops/${last.id}/fail`, {
    headers: { ...h, "Idempotency-Key": crypto.randomUUID() },
    data: { reason: "shop_closed" },
  });
  expect(fail.ok()).toBeTruthy();
  await expect(page.getByRole("heading", { name: "Exceptions" })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText(/^Waiting for owners: /)).toBeVisible({ timeout: 15_000 });
  const was = before?.match(/van schedule #(\d+)/)?.[1];
  await expect(page.getByText(/van schedule #\d+/)).toHaveText(new RegExp(`van schedule #${was}\\b`));
  await expect(page.getByText(/: Shop was closed, /)).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/delivery-replanned-1440-light.png`, fullPage: true });
  await shots(page, "delivery", "/delivery", async () => {
    await expect(page.getByRole("heading", { level: 1, name: "Delivery" })).toBeVisible();
    await expect(page.getByText(/^Next van: /)).toBeVisible({ timeout: 15_000 });
  });
});

test("settings: the admin sees four views; the accountant only policy and Simulated", async ({ page, browser }) => {
  admin = await session(page, ADMIN);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/settings");
  await expect(page.getByRole("heading", { level: 1, name: "Settings" })).toBeVisible();
  await expect(page.getByText("60%")).toBeVisible();
  for (const v of ["Policy", "Consent", "People", "Simulated"]) await expect(page.getByRole("radio", { name: v })).toBeVisible();
  // Arrow keys move along the radio group.
  await page.getByRole("radio", { name: "Policy" }).focus();
  await page.keyboard.press("ArrowRight");
  await expect(page.getByRole("radio", { name: "Consent" })).toBeFocused();
  await expect(page.getByRole("heading", { name: "Consent records" })).toBeVisible();
  await expect(page.getByText(/^Given /).first()).toBeVisible({ timeout: 15_000 });
  await page.screenshot({ path: `${SHOTS}/settings-consent-1440-light.png`, fullPage: true });
  await page.getByRole("radio", { name: "People" }).click();
  await expect(page.getByRole("heading", { name: "Who can sign in" })).toBeVisible();
  await expect(page.getByText(/\+91|90000/)).toHaveCount(0); // names and roles only
  await page.screenshot({ path: `${SHOTS}/settings-people-1440-light.png`, fullPage: true });
  await page.getByRole("radio", { name: "Simulated" }).click();
  await page.screenshot({ path: `${SHOTS}/settings-simulated-1440-light.png`, fullPage: true });
  await shots(page, "settings", "/settings", async () => {
    await expect(page.getByText("60%")).toBeVisible({ timeout: 15_000 });
  });

  const ctx = await browser.newContext();
  const acct = await ctx.newPage();
  await session(acct, ACCOUNTANT);
  await acct.goto("/settings");
  await expect(acct.getByText("60%")).toBeVisible({ timeout: 15_000 });
  await expect(acct.getByRole("radio")).toHaveCount(2);
  await expect(acct.locator("main").getByRole("alert")).toHaveCount(0); // no error state for a view they cannot open
  await ctx.close();
});

test("the gear menu opens Settings; the skip link reaches the page; reduced motion leaves the book at rest", async ({ browser }) => {
  const ctx = await browser.newContext({ reducedMotion: "reduce" });
  const page = await ctx.newPage();
  await session(page, ADMIN);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/agent");
  await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  await page.keyboard.press("Tab");
  await expect(page.getByRole("link", { name: "Skip to content" })).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL(/#main$/);
  await page.screenshot({ path: `${SHOTS}/book-reduced-motion-1440-light.png`, fullPage: true });
  await page.getByRole("banner").getByRole("button", { name: SHELL_SETTINGS }).click();
  await page.getByRole("menuitem", { name: "Settings" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await ctx.close();
});

test("every other page at 1440, 1280 and 390, light and dark", async ({ page }) => {
  test.setTimeout(600_000); // 48 screenshots; a loaded laptop can take minutes
  await session(page, ADMIN);
  for (const [name, path, title] of [
    ["book", "/agent", /book$/],
    ["lots", "/lots", "At-risk lots"],
    ["approvals", "/approvals", "Approvals"],
    ["daybook", "/daybook", "Agent log"],
    ["documents", "/documents", "Documents"],
    ["whatif", "/whatif", "What-if: without and with Stockbridge"],
    ["evals", "/evals", "Results"],
    ["twin", "/twin", "Stock by shop"],
  ] as const) {
    await shots(page, name, path, async () => {
      await expect(page.getByRole("heading", { level: 1, name: title })).toBeVisible({ timeout: 15_000 });
      await page.waitForLoadState("networkidle").catch(() => {});
    });
  }
});
