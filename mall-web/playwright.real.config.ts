import { defineConfig, devices } from '@playwright/test'

// Separate server and browser context ensure this gate cannot reuse the MSW dev server.
export default defineConfig({
  testDir: 'tests/real-e2e',
  workers: 1,
  retries: 0,
  use: {
    baseURL: 'http://127.0.0.1:5175',
    serviceWorkers: 'block',
    trace: 'retain-on-failure',
  },
  webServer: {
    command: 'npm run dev -- --port 5175 --strictPort',
    url: 'http://127.0.0.1:5175',
    reuseExistingServer: false,
    env: {
      VITE_ENABLE_MOCK: 'false',
      VITE_USE_REAL_ACCOUNT_API: 'true',
      VITE_USE_REAL_CATEGORY_API: 'true',
      VITE_USE_REAL_PRODUCT_API: 'true',
      VITE_USE_REAL_CART_API: 'true',
      VITE_USE_REAL_CHECKOUT_API: 'true',
      VITE_USE_REAL_ORDER_API: 'true',
      VITE_USE_REAL_SEARCH_API: 'true',
    },
  },
  projects: [{ name: 'real-chromium', use: { ...devices['Desktop Chrome'] } }],
})
