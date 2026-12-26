import { defineConfig } from "@playwright/test";

/** Runs the web build of the app against the stack of compose.yaml. Both have to be there already. */
export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  workers: 2,
  timeout: 120_000,
  expect: { timeout: 30_000 },
  forbidOnly: !!process.env.CI,
  reporter: "list",
  webServer: { command: "node e2e/server.mjs", url: "http://localhost:13020", reuseExistingServer: false },
  use: {
    actionTimeout: 30_000,
    baseURL: "http://localhost:13020",
    channel: process.env.E2E_CHANNEL,
    viewport: { width: 390, height: 844 },
    deviceScaleFactor: 2,
    hasTouch: true,
    locale: "vi-VN",
    permissions: ["clipboard-read", "clipboard-write"],
    trace: "retain-on-failure",
  },
});
