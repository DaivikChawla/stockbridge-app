import { expect, test, type Page } from "@playwright/test";

/**
 * Task 31: the day book's Recoveries list after two failure drills run through the API (a sale sent late from a
 * phone's outbox, and a bill settled by one tap). It WRITES (demo reset, sales), so it runs only against an API on a
 * throwaway Postgres, never Supabase:
 *   E2E_THROWAWAY_DB=1 pnpm e2e e2e/p31.spec.ts
 * Screenshots land in docs/screens/p31/.
 */
test.skip(process.env.E2E_THROWAWAY_DB !== "1", "Writes data: set E2E_THROWAWAY_DB=1 with the API on a throwaway Postgres.");

const SHOTS = "../docs/screens/p31";
const ADMIN = "+919000000001";
const SRI_SAI_OWNER = "+919000000101";

async function token(page: Page, phone: string) {
  const r = await page.request.post("/api/v1/auth/otp/verify", { data: { phone, code: "123456" } });
  expect(r.ok()).toBeTruthy();
  return r.json();
}

test("recoveries show on the day book at 1440 and 390, light and dark", async ({ page }) => {
  const admin = await token(page, ADMIN);
  const ah = { Authorization: `Bearer ${admin.token}` };
  expect((await page.request.post("/api/v1/demo/reset", { headers: ah })).ok()).toBeTruthy();

  const owner = await token(page, SRI_SAI_OWNER);
  const oh = { Authorization: `Bearer ${owner.token}` };
  const shop = owner.me.shops[0].id as string;
  // Drill a: a sale made 12 minutes ago, sent now from the outbox.
  const late = await page.request.post("/api/v1/sales", {
    headers: { ...oh, "Idempotency-Key": crypto.randomUUID() },
    data: {
      shop_id: shop,
      items: [{ item_id: "tata_salt_1kg", qty: 1 }],
      payment_source: "upi",
      paid_paise: 2800,
      client_created_at: new Date(Date.now() - 12 * 60_000).toISOString(),
    },
  });
  expect(late.status()).toBe(201);
  // Drill c: "ek surf ek good day", ₹30 by UPI: one question, one tap.
  const heard = await page.request.post(`/api/v1/counter/${shop}/heard`, {
    headers: oh,
    data: { text: "ek surf ek good day de do", utterance_id: crypto.randomUUID() },
  });
  expect(heard.ok()).toBeTruthy();
  const paid = await page.request.post("/api/v1/payments/notification", {
    headers: oh,
    data: {
      shop_id: shop,
      amount_paise: 3000,
      upi_app: "phonepe",
      posted_at: new Date().toISOString(),
      notification_hash: crypto.randomUUID().replaceAll("-", ""),
    },
  });
  const bill = await paid.json();
  expect(bill.status).toBe("needs_answer");
  const tap = await page.request.post(`/api/v1/sales/${bill.sale.id}/answer`, {
    headers: oh,
    data: { line: bill.sale.question.line, item_id: "surf_20" },
  });
  expect(tap.ok()).toBeTruthy();

  const value = JSON.stringify({ token: admin.token, expiresAt: admin.expires_at, me: admin.me, simulated: admin.simulated_otp });
  await page.addInitScript((v) => window.localStorage.setItem("sb.session", v), value);
  for (const scheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    for (const width of [1440, 390]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      await page.goto("/daybook");
      const list = page.getByRole("region", { name: "Recoveries" }).or(page.locator("[aria-labelledby=recoveries-title]"));
      await expect(list.getByText("The owner settled it with one tap.")).toBeVisible();
      await expect(list.getByText("arrived on reconnect.")).toBeVisible();
      await page.screenshot({ path: `${SHOTS}/daybook-recoveries-${width}-${scheme}.png`, fullPage: true });
    }
  }
});
