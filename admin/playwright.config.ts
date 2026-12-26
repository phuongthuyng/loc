import { defineConfig, devices } from "@playwright/test";

/** Runs against the stack of compose.yaml, which has to be up already. */
export default defineConfig({
  testDir: "e2e",
  workers: 1,
  timeout: 90_000,
  expect: { timeout: 15_000 },
  forbidOnly: !!process.env.CI,
  reporter: "list",
  use: {
    actionTimeout: 30_000,
    ...devices["Desktop Chrome"],
    baseURL: process.env.E2E_ADMIN_URL ?? "http://localhost:3001",
    channel: process.env.E2E_CHANNEL,
    locale: "vi-VN",
    trace: "retain-on-failure",
  },
});
