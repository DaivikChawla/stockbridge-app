import { defineConfig, devices } from "@playwright/test";

/**
 * Smoke tests against a running dashboard and API (not in CI: they need the seeded backend).
 *   backend: DEMO_MODE=true uv run uvicorn app.main:app --port 8000
 *   web:     pnpm dev
 *   then:    pnpm e2e            (E2E_BASE_URL to point elsewhere)
 * Screenshots land in docs/screens/web/. e2e/agent.spec.ts writes data: it runs only with E2E_THROWAWAY_DB=1.
 */
export default defineConfig({
  testDir: "e2e",
  timeout: 60_000,
  workers: 1,
  reporter: "list",
  use: {
    baseURL: process.env.E2E_BASE_URL ?? "http://localhost:3000",
    trace: "retain-on-failure",
  },
  projects: [
    {
      name: "chromium",
      use: {
        ...devices["Desktop Chrome"],
        // PW_CHROMIUM_PATH: reuse an already-downloaded browser instead of fetching a new one (small disks).
        launchOptions: process.env.PW_CHROMIUM_PATH ? { executablePath: process.env.PW_CHROMIUM_PATH } : {},
      },
    },
  ],
});
