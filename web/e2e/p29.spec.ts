import { expect, test, type APIRequestContext, type Page } from "@playwright/test";

/**
 * Prompt 29: documents (with the Simulated marker of issue #60 and the accountant's Simulated Tally export), the
 * Without and with what-if, and the evals page. It WRITES (demo reset, a cycle, simulated answers, an export
 * approval), so it runs only against an API on a throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p29.spec.ts
 * Screenshots land in docs/screens/p29/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "serial" });

const SHOTS = "../docs/screens/p29";
const ADMIN = "+919000000001";
const ACCOUNTANT = "+919000000002";

async function session(page: Page, phone: string): Promise<string> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  return s.token as string;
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

async function shots(page: Page, name: string, path: string, ready: () => Promise<void>) {
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto(path);
      await ready();
      await page.screenshot({ path: `${SHOTS}/${name}-${width}-${scheme}.png`, fullPage: true });
    }
  }
  await page.emulateMedia({ colorScheme: "light" });
}

test("documents say Simulated; the accountant approves and downloads the Simulated Tally file", async ({ page, browser }) => {
  test.setTimeout(180_000);
  const token = await session(page, ADMIN);
  const me = await (await page.request.get("/api/v1/me", { headers: { Authorization: `Bearer ${token}` } })).json();
  const routeId = me.routes[0].id as string;
  const cycle = await simulatedCycle(page.request, token, routeId);
  expect(cycle.status).toBe("done");

  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/documents");
  await expect(page.getByRole("heading", { level: 1, name: "Documents" })).toBeVisible();
  const list = page.getByRole("region", { name: "Drafts" });
  // ADR-042: no tag on each draft in the list; the open draft says it rests on a demo answer.
  await expect(list.getByText("Simulated")).toHaveCount(0);
  await expect(page.getByRole("article").getByText("An owner's yes here was Simulated.")).toBeVisible();
  await expect(page.getByText("Waiting for the accountant", { exact: true }).first()).toBeVisible();
  await shots(page, "documents", "/documents", async () => {
    await expect(page.getByRole("heading", { level: 1, name: "Documents" })).toBeVisible();
    await expect(page.getByText("An owner's yes here was Simulated.")).toBeVisible();
  });

  // The accountant: lands on Documents, approves a move's draft, downloads the Simulated Tally file.
  const ctx = await browser.newContext();
  const acct = await ctx.newPage();
  await session(acct, ACCOUNTANT);
  await acct.setViewportSize({ width: 1440, height: 1000 });
  await acct.goto("/");
  await expect(acct).toHaveURL(/\/documents/);
  await acct.getByRole("radio", { name: /Moves/ }).click();
  // A row other than the first, at desktop width: the slip beside the list changes; no sheet, nothing blocked.
  await acct.getByRole("region", { name: "Drafts" }).getByRole("button").nth(1).click();
  await expect(acct.getByRole("dialog")).toHaveCount(0);
  await acct.getByRole("article").getByRole("button", { name: "Approve and export" }).click();
  await expect(acct.getByRole("article").getByRole("img", { name: "Exported" })).toBeVisible();
  const dl = acct.waitForEvent("download");
  await acct.getByRole("button", { name: "Download for Tally" }).click();
  const file = await dl;
  expect(file.suggestedFilename()).toMatch(/tally-simulated\.csv$/);
  const text = await (await file.createReadStream()).toArray().then((c) => Buffer.concat(c).toString("utf8"));
  expect(text.split("\n")[0]).toMatch(/^export,voucher_type/);
  expect(text).toContain("Simulated Tally export");
  expect(text.trim().split("\n").slice(1).every((r) => r.endsWith(",yes"))).toBeTruthy();
  await acct.screenshot({ path: `${SHOTS}/documents-exported-1440-light.png`, fullPage: true });
  await ctx.close();
});

test("without and with: toggle, day stepper and a what-if", async ({ page }) => {
  test.setTimeout(120_000);
  await session(page, ADMIN);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/whatif");
  await expect(page.getByRole("heading", { level: 1, name: "What-if: without and with Stockbridge" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "If nothing moves" })).toBeVisible({ timeout: 30_000 });
  await page.getByRole("radio", { name: "With Stockbridge" }).click();
  await expect(page.getByRole("heading", { name: "With the agent" })).toBeVisible();
  await expect(page.getByText("Saved from expiry")).toBeVisible();
  // Every yes in this run came from the demo panel: the savings already approved say Simulated (issue #60).
  await expect(page.getByText(/rests on Simulated yeses, not owners'$/)).toBeVisible();
  await expect(page.getByText(/approved to move on a Simulated yes/).first()).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/whatif-with-1440-light.png`, fullPage: true });
  await page.getByRole("button", { name: "Earlier day" }).click();
  await expect(page.getByText(/^Expiring by /)).toBeVisible();
  await page.getByRole("button", { name: "Less: Demand" }).click();
  await page.getByRole("button", { name: "More: Van late by" }).click();
  await expect(page.getByText("Working it out again")).toBeHidden({ timeout: 30_000 });
  await page.screenshot({ path: `${SHOTS}/whatif-scenario-1440-light.png`, fullPage: true });
  await shots(page, "whatif", "/whatif", async () => {
    await expect(page.getByRole("heading", { name: "If nothing moves" })).toBeVisible({ timeout: 30_000 });
  });
});

test("impact and evals quote the committed results", async ({ page }) => {
  await session(page, ADMIN);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/evals");
  await expect(page.getByRole("heading", { level: 1, name: "Results" })).toBeVisible();
  await expect(page.getByText("₹24,88,353").first()).toBeVisible();
  await expect(page.getByText("₹93,709").first()).toBeVisible();
  await expect(page.getByText("Not measured yet")).toBeVisible(); // speech: pending, never a zero
  await shots(page, "evals", "/evals", async () => {
    await expect(page.getByText("₹24,88,353").first()).toBeVisible();
  });
});
