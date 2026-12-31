import { defineConfig } from '@playwright/test'

// Runs against the real thing in Docker. "npm run e2e" starts a copy of its own and removes it afterwards.
export default defineConfig({
  testDir: 'e2e',
  timeout: 90_000,
  expect: { timeout: 10_000 },
  reporter: 'list',
  use: {
    baseURL: process.env.BASE_URL,
    // Microsoft Edge comes with Windows, so nothing has to be downloaded there.
    channel: process.platform === 'win32' ? 'msedge' : undefined,
    trace: 'retain-on-failure',
  },
})
