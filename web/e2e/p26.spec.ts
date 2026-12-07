import { expect, test, type Page } from "@playwright/test";

/**
 * Task 26: what the driver reported at the door shows on the dashboard's delivery view (the exceptions and the
 * stops' states). Read-only: it signs in and takes screenshots of a day that the delivery app already worked on
 * (counted, confirmed, a shop closed). Run it after a delivery-app session against a throwaway Postgres:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p26.spec.ts
 * Screenshots land in docs/screens/p26/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Needs a day worked on by the delivery app on a throwaway Postgres.");

const SHOTS = "../docs/screens/p26";
const ADMIN = "+919000000001";

async function signIn(page: Page) {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone: ADMIN, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
}

test("the driver's exceptions show on the delivery view", async ({ page }) => {
  await signIn(page);
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto("/delivery");
      await expect(page.getByRole("heading", { name: "Stops in order" })).toBeVisible({ timeout: 15_000 });
      await expect(page.getByRole("heading", { name: "Exceptions" })).toBeVisible({ timeout: 15_000 });
      await expect(page.getByText(/: Shop was closed, /)).toBeVisible();
      await expect(page.getByText(/^Took \d+ of \d+ × .*: flagged for the office$/).first()).toBeVisible();
      await page.screenshot({ path: `${SHOTS}/delivery-${width}-${scheme}.png`, fullPage: true });
    }
  }
});
