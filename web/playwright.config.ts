import { defineConfig, devices } from "@playwright/test";

/**
 * End-to-end tests against a running dashboard and a seeded API. CI runs agent.spec.ts and p32.spec.ts on a
 * throwaway Postgres (.github/workflows/e2e.yml); run the others by hand.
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
