import { expect, test, type Page } from "@playwright/test";

/**
 * Prompt 28: a full agent cycle on the route book, answered through the Simulated "Answer for owners" sheet, then
 * the day book must hold every family a judge reads. It WRITES (demo reset, a cycle, answers), so it runs only
 * against an API on a throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/agent.spec.ts
 * Screenshots land in docs/screens/p28/.
 */
test.skip(!process.env.E2E_THROWAWAY_DB, "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");
test.describe.configure({ mode: "serial" });

const SHOTS = "../docs/screens/p28";
const ADMIN = "+919000000001";
const FAMILIES = ["Saw", "Refused", "Planned", "Asked", "Heard", "Remembered", "Re-planned", "Committed", "Routed"];
const PAGES = [
  ["agent", "/agent"],
  ["lots", "/lots"],
  ["approvals", "/approvals"],
  ["daybook", "/daybook"],
] as const;

async function session(page: Page): Promise<string> {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone: ADMIN, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const value = JSON.stringify({ token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  return s.token as string;
}

test("a full cycle on the route book with simulated answers", async ({ page }) => {
  test.setTimeout(180_000);
  await page.setViewportSize({ width: 1440, height: 1000 });
  const token = await session(page);
  const reset = await page.request.post("/api/v1/demo/reset", { headers: { Authorization: `Bearer ${token}` } });
  expect(reset.ok()).toBeTruthy();

  await page.goto("/agent");
  await expect(page.getByRole("heading", { level: 1, name: /book$/ })).toBeVisible();
  await page.getByRole("button", { name: "Run agent" }).click();
  await expect(page.getByRole("status").filter({ hasText: /Waiting for \d+ owners? to answer/ })).toBeVisible({
    timeout: 30_000,
  });
  await expect(page.getByRole("heading", { name: "Lots in this run" })).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/agent-asking-1440-light.png` });

  // Answer as the owners: Manjunatha takes only 4 of 6 Horlicks, Mahaveer says no to Bournvita, the rest say yes.
  await page.getByRole("button", { name: /Answer for owners/ }).click();
  const sheet = page.getByRole("dialog");
  await expect(sheet.getByRole("heading", { name: /Answer for owners/ })).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/answer-sheet-1440-light.png` });
  let saidNo = false;
  for (let i = 0; i < 40; i++) {
    const rows = sheet.getByRole("listitem");
    if ((await rows.count()) === 0) {
      if (await page.getByRole("status").filter({ hasText: "Plan complete" }).isVisible()) break;
      await page.waitForTimeout(500);
      continue;
    }
    const row = rows.first();
    const q = (await row.getAttribute("aria-label")) ?? "";
    if (/take 6 × Horlicks/.test(q)) {
      await row.getByRole("button", { name: "Fewer" }).click(); // the minus step: 5 → 4
      await row.getByRole("button", { name: "Only 4" }).click();
    } else if (!saidNo && /take \d+ × Bournvita/.test(q)) {
      saidNo = true;
      await row.getByRole("button", { name: "No" }).click();
    } else {
      await row.getByRole("button", { name: "Yes" }).click();
    }
    await expect(sheet.getByRole("listitem", { name: q })).toHaveCount(0, { timeout: 15_000 });
  }
  // The sheet closes by itself once the last answer is in and the plan has settled (judge review D1).
  await expect(sheet).toBeHidden({ timeout: 30_000 });

  // The open book updated live (no reload): the plan is complete and the stamps landed.
  await expect(page.getByRole("status").filter({ hasText: "Plan complete" })).toBeVisible({ timeout: 30_000 });
  await page.getByRole("button", { name: /Horlicks 500 g/ }).click();
  await expect(page.getByRole("img", { name: "Only 4" })).toBeVisible();
  await expect(page.getByRole("img", { name: "Planned 6, now 4" })).toBeVisible();
  await expect(page.getByText("Re-planned around 2 noes and smaller yeses")).toBeVisible();

  // The day book has every family a judge reads.
  // Agent log sits under "More", which starts collapsed (judge review D7).
  await page.getByRole("navigation").getByRole("button", { name: "More" }).first().click();
  await page.getByRole("link", { name: "Agent log" }).first().click();
  await expect(page.getByRole("heading", { level: 1, name: "Agent log" })).toBeVisible();
  for (const f of FAMILIES) await expect(page.getByRole("radio", { name: new RegExp(`^${f} \\d+$`) })).toBeVisible();
  await expect(page.getByText(/Both answers are in \(demo answers from the dashboard\)/).first()).toBeVisible();
});

test("screens at 1440 and 390, light and dark", async ({ page }) => {
  test.setTimeout(180_000);
  await session(page);
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      for (const [name, path] of PAGES) {
        await page.goto(path);
        await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
        await page.waitForTimeout(2_500); // data, the unfold and the count-ups settle
        await page.screenshot({ path: `${SHOTS}/${name}-${width}-${scheme}.png`, fullPage: name !== "daybook" });
      }
    }
  }
  // A refused lot: why it won't move and the claim slip.
  await page.emulateMedia({ colorScheme: "light" });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/agent");
  await page.getByRole("button", { name: /Bread 400 g/ }).click();
  await expect(page.getByRole("heading", { name: "Why it won't move" })).toBeVisible();
  await expect(page.getByText(/^CLM-/)).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/agent-refused-1440-light.png` });
  // The at-risk drawer.
  await page.goto("/lots");
  await page.getByRole("button", { name: /Bournvita 500 g/ }).click();
  await expect(page.getByRole("dialog").getByText("In the latest plan")).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/lots-drawer-1440-light.png` });
});
