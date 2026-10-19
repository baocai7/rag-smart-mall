import { defineConfig, devices } from '@playwright/test'

export default defineConfig({
  testDir: 'tests/e2e',
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  use: {
    baseURL: process.env.PLAYWRIGHT_BASE_URL || 'http://127.0.0.1:5176',
    trace: 'on-first-retry',
  },
  webServer: {
    command: 'npm run dev -- --port 5176 --strictPort',
    url: 'http://127.0.0.1:5176',
    reuseExistingServer: false,
    env: {
      VITE_ENABLE_MOCK: 'true',
      VITE_USE_REAL_ACCOUNT_API: 'false',
      VITE_USE_REAL_CATEGORY_API: 'false',
      VITE_USE_REAL_PRODUCT_API: 'false',
      VITE_USE_REAL_CART_API: 'false',
      VITE_USE_REAL_CHECKOUT_API: 'false',
      VITE_USE_REAL_ORDER_API: 'false',
      VITE_USE_REAL_SEARCH_API: 'false',
    },
    timeout: 120_000,
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
