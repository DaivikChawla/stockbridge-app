import { expect, test, type Page } from "@playwright/test";

/**
 * p49 judge QA fixes. WRITES (demo reset, a cycle, answers), so it runs only against an API on a throwaway Postgres:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p49.spec.ts
 * The "One shop says No" run: round 2 asks New Hira only for more, the finished book offers the van route and
 * "Start the demo again" (an in-page confirm), not a second Run agent. Screenshots land in docs/screens/p49/.
 */
test.skip(!process.env.E2E_THROWAWAY_DB, "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "serial" });

const SHOTS = "../docs/screens/p49";
const ADMIN = "+919000000001";
const SIZES = [
  ["1440", { width: 1440, height: 1000 }],
  ["390", { width: 390, height: 844 }],
] as const;

async function session(page: Page, theme: "light" | "dark" = "light"): Promise<string> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone: ADMIN, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript(
    ([v, th]) => {
      window.localStorage.setItem("sb.session", v);
      window.localStorage.setItem("sb.theme", JSON.stringify(th));
    },
    [value, theme] as const,
  );
  return s.token as string;
}

test("one shop says No: round 2 asks only for more, then the book offers the van route and a fresh start", async ({ page }) => {
  test.setTimeout(240_000);
  await page.setViewportSize({ width: 1440, height: 1000 });
  const token = await session(page);
  expect((await page.request.post("/api/v1/demo/reset", { headers: { Authorization: `Bearer ${token}` } })).ok()).toBeTruthy();

  await page.goto("/agent");
  await page.getByRole("button", { name: "Run agent" }).click();
  await expect(page.getByRole("button", { name: /Answer for owners/ })).toBeEnabled({ timeout: 30_000 });
  await page.getByRole("button", { name: /Answer for owners/ }).click();
  const sheet = page.getByRole("dialog");
  // Manjunatha says No to its 6 Horlicks (the "One shop says No" beat, on a fixed shop: the sheet's one-tap No picks
  // the first take, whose order varies); the rest say yes, then round 2 asks New Hira for more.
  await sheet
    .getByRole("listitem", { name: "Manjunatha Provisions: take 6 × Horlicks 500 g" })
    .getByRole("button", { name: "No", exact: true })
    .click();
  await expect(sheet.getByRole("listitem", { name: "Manjunatha Provisions: take 6 × Horlicks 500 g" })).toHaveCount(0, {
    timeout: 15_000,
  });
  await sheet.getByRole("button", { name: /Say yes to all/ }).click();
  const more = sheet.getByRole("listitem", { name: /New Hira Provisions: take \d+ more × Horlicks 500 g \(already agreed: 3\)/ });
  await expect(more).toBeVisible({ timeout: 30_000 });
  await page.screenshot({ path: `${SHOTS}/answer-sheet-take-more-1440-light.png` });
  await sheet.getByRole("button", { name: /Say yes to all/ }).click();
  await expect(sheet).toBeHidden({ timeout: 45_000 });

  // Finished: the next step is the van route; a new run is a quiet, labelled link; no "Run agent" invitation.
  await expect(page.getByText("Approved. The van route and the drafts are ready.")).toBeVisible({ timeout: 30_000 });
  await expect(page.getByRole("button", { name: "Run agent" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Start a new run" })).toBeVisible();
  await expect(page.getByRole("button", { name: /Start the demo again/ })).toBeVisible();

  await page.goto("/approvals");
  await expect(page.getByText(/Take \d+ more × Horlicks 500 g/).filter({ visible: true }).first()).toBeVisible({ timeout: 15_000 });
  await expect(page.getByText("3 already agreed earlier, not asked again").filter({ visible: true }).first()).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/approvals-take-more-1440-light.png`, fullPage: true });

  await page.goto("/daybook");
  await expect(page.getByText(/New Hira Provisions already agreed to take 3 × Horlicks 500 g/).first()).toBeVisible({
    timeout: 15_000,
  });
  await expect(page.getByText(/\b1 moves\b|\b1 lots\b|\b1 shops\b/)).toHaveCount(0);
});

for (const theme of ["light", "dark"] as const) {
  for (const [w, size] of SIZES) {
    test(`screens ${w} ${theme}`, async ({ page }) => {
      await page.setViewportSize(size);
      await session(page, theme);
      await page.goto("/agent");
      await expect(page.getByText("Approved. The van route and the drafts are ready.")).toBeVisible({ timeout: 30_000 });
      await page.screenshot({ path: `${SHOTS}/book-done-${w}-${theme}.png` });
      await page.getByRole("button", { name: /Start the demo again/ }).click();
      await expect(page.getByRole("dialog", { name: "Start the demo again?" })).toBeVisible();
      await expect(page.getByText("Puts the demo route back to its start for everyone using the demo.")).toBeVisible();
      await page.screenshot({ path: `${SHOTS}/reset-dialog-${w}-${theme}.png` });
      await page.getByRole("button", { name: "Keep this run" }).click();
      await expect(page.getByRole("dialog")).toBeHidden();

      await page.goto("/daybook");
      await expect(page.getByRole("radiogroup")).toBeVisible({ timeout: 15_000 });
      // The filter row never makes the page scroll sideways.
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
      expect(overflow).toBeLessThanOrEqual(0);
      await page.screenshot({ path: `${SHOTS}/agent-log-${w}-${theme}.png` });

      await page.goto("/approvals");
      await expect(page.getByText(/Take \d+ more × Horlicks 500 g/).filter({ visible: true }).first()).toBeVisible({ timeout: 15_000 });
      await page.screenshot({ path: `${SHOTS}/approvals-${w}-${theme}.png`, fullPage: true });

      await page.goto("/evals");
      await expect(page.getByText("That is ₹24.9 lakh down to ₹0.94 lakh, −96%.")).toBeVisible({ timeout: 15_000 });
      await expect(page.getByText("UPI bills saved correct with no tap, rules + LLM parser + checksum")).toBeVisible();
      await page.screenshot({ path: `${SHOTS}/results-${w}-${theme}.png`, fullPage: true });

      await page.goto("/no-such-page");
      await expect(page.getByRole("heading", { name: "This page is not in the book" })).toBeVisible();
      await page.screenshot({ path: `${SHOTS}/not-found-${w}-${theme}.png` });
    });
  }
}

test("Start the demo again puts the route back to its start", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 });
  await session(page);
  await page.goto("/agent");
  await page.getByRole("button", { name: /Start the demo again/ }).click();
  await page.getByRole("button", { name: "Start again" }).click();
  await expect(page.getByRole("dialog")).toBeHidden({ timeout: 30_000 });
  // Back to the start: the agent has not run on the fresh route yet.
  await expect(page.getByRole("button", { name: "Run agent" })).toBeVisible({ timeout: 30_000 });
  await page.screenshot({ path: `${SHOTS}/book-after-reset-1440-light.png` });
});
