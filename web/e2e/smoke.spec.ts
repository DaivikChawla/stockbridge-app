import { expect, test, type Page } from "@playwright/test";

const SHOTS = "../docs/screens/web";
const ADMIN = "9000000001";

async function signIn(page: Page, phone = ADMIN) {
  await page.goto("/login");
  await page.locator("input[name=phone]").fill(phone);
  await page.getByRole("button", { name: "Send code" }).click();
  await page.locator("input[name=code]").fill("123456");
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page).toHaveURL(/\/agent/); // the admin lands on the route book (prompt 28)
}

/**
 * The API allows 5 code requests per phone per 10 minutes, so only the first test signs in through the form; the
 * rest verify the (simulated) code directly and start with that session in the browser.
 */
async function withSession(page: Page, phone = `+91${ADMIN}`) {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  const s = await r.json();
  const session = { token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp };
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), JSON.stringify(session));
  await page.goto("/overview");
}

/** Wait for data and the live socket, then give map tiles a moment (the open socket means never "networkidle"). */
async function settled(page: Page, live = "Live") {
  await expect(page.getByRole("status").filter({ hasText: live })).toBeVisible({ timeout: 20_000 });
  await page.waitForTimeout(1_500);
}

test("login → overview → twin at 1440", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/login");
  await expect(page.getByText("Simulated OTP")).toBeVisible();
  await page.screenshot({ path: `${SHOTS}/login-1440-light.png` });

  await signIn(page);
  await page.goto("/overview");
  await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible();
  await expect(page.getByText("Stock at risk")).toBeVisible();
  await expect(page.getByText(/^₹[\d,]+$/).first()).toBeVisible();
  await expect(page.getByText(/Refused: \d+ days? left/)).toBeVisible();
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/overview-1440-light.png`, fullPage: true });

  await page.getByRole("link", { name: "Stock by shop" }).first().click();
  await expect(page.getByRole("heading", { name: "Stock by shop" })).toBeVisible();
  await expect(page.getByRole("table")).toBeVisible();
  await expect(page.getByRole("rowheader").first()).toBeVisible();
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/twin-1440-light.png` });

  await page.getByRole("button", { name: "Open Sri Sai Super Mart" }).click();
  await expect(page.getByRole("dialog")).toContainText("Lots by batch and expiry");
  await expect(page.getByRole("dialog")).toContainText("units sold a day");
  await page.waitForTimeout(400); // the sheet's slide-in
  await page.screenshot({ path: `${SHOTS}/twin-drawer-1440-light.png` });
});

test("dark theme and the command palette", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 });
  await withSession(page);
  await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible();
  await page.keyboard.press("ControlOrMeta+k");
  await page.getByPlaceholder("Type a shop, an item or a page").fill("dark");
  await page.keyboard.press("Enter");
  await expect(page.locator("html")).toHaveClass(/dark/);
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/overview-1440-dark.png`, fullPage: true });
  await page.goto("/twin");
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/twin-1440-dark.png` });
});

test("glance view at 390", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await withSession(page);
  await expect(page.getByRole("link", { name: "Open the route book" })).toBeVisible();
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/overview-390-light.png` });
  await page.screenshot({ path: `${SHOTS}/overview-390-light-full.png`, fullPage: true });
  await page.getByRole("button", { name: "Open menu" }).click();
  await page.getByRole("link", { name: "Stock by shop" }).click();
  await expect(page.getByRole("table")).toBeVisible();
  await settled(page);
  await page.screenshot({ path: `${SHOTS}/twin-390-light.png` });
});

test("Hindi", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 });
  await withSession(page);
  await page.getByRole("button", { name: "Settings" }).click();
  await page.getByRole("menuitemradio", { name: "हिन्दी" }).click();
  await expect(page.locator("html")).toHaveAttribute("lang", "hi");
  await settled(page, "लाइव");
  await page.screenshot({ path: `${SHOTS}/overview-1440-hi.png` });
});

test("the office only: a shop owner is turned away", async ({ page }) => {
  await page.goto("/login");
  await page.locator("input[name=phone]").fill("9000000101");
  await page.getByRole("button", { name: "Send code" }).click();
  await page.locator("input[name=code]").fill("123456");
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText(/distributor.s office/)).toBeVisible(); // ("distributor's office");
  await expect(page).toHaveURL(/\/login/);
});
