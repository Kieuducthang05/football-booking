import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './demo-e2e',
  workers: 1,
  retries: 0,
  forbidOnly: true,
  reporter: 'list',
  timeout: 90_000,
  outputDir: process.env.DEMO_DIR + '/artifacts',
  use: {
    browserName: 'chromium',
    baseURL: 'http://localhost:5173',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
    actionTimeout: 12_000,
  },
})
