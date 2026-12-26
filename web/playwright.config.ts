import { defineConfig, devices } from "@playwright/test";

/** Runs against the stack of compose.yaml, which has to be up already. */
export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  workers: 3,
  timeout: 60_000,
  expect: { timeout: 15_000 },
  forbidOnly: !!process.env.CI,
  reporter: "list",
  use: {
    actionTimeout: 30_000,
    ...devices["Desktop Chrome"],
    baseURL: process.env.E2E_WEB_URL ?? "http://localhost:3000",
    channel: process.env.E2E_CHANNEL,
    locale: "vi-VN",
    trace: "retain-on-failure",
  },
});
