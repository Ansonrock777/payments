import { defineConfig, devices } from "@playwright/test";

/** STACK=running: use "npm run stack" and "npm run dev" from other terminals instead of starting them. */
const running = process.env.STACK === "running";

export default defineConfig({
  forbidOnly: !!process.env.CI,
  reporter: "list",
  workers: 1, // the tests share one database, and one of them empties the list of dead jobs
  projects: [
    { name: "unit", testDir: "tests/unit" },
    {
      name: "e2e",
      testDir: "tests/e2e",
      use: {
        ...devices["Desktop Chrome"],
        // The Chrome that is already on this computer. PW_CHANNEL=chromium takes Playwright's own.
        channel: process.env.PW_CHANNEL ?? "chrome",
        baseURL: "http://localhost:3001",
        trace: "retain-on-failure",
      },
    },
  ],
  // npx playwright test --project=unit needs neither (NO_STACK in package.json).
  webServer:
    running || process.env.NO_STACK
      ? undefined
      : [
          { command: "node tests/stack.mjs", url: "http://localhost:8093", timeout: 180_000 },
          { command: "npm run dev", url: "http://localhost:3001", timeout: 120_000 },
        ],
  globalTeardown: running || process.env.NO_STACK ? undefined : "./tests/teardown.ts",
});
