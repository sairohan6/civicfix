import { defineConfig } from '@playwright/test'

// Runs against the real thing in Docker. "npm run e2e" starts a copy of its own and removes it afterwards.
export default defineConfig({
  testDir: 'e2e',
  timeout: 90_000,
  expect: { timeout: 10_000 },
  forbidOnly: Boolean(process.env.CI),
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: process.env.BASE_URL,
    // Microsoft Edge comes with Windows, so nothing has to be downloaded there.
    channel: process.env.CI ? undefined : process.platform === 'win32' ? 'msedge' : undefined,
    trace: 'retain-on-failure',
  },
})
