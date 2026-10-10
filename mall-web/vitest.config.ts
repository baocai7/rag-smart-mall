import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  test: {
    environment: 'jsdom',
    globals: false,
    include: ['tests/unit/**/*.spec.ts', 'tests/component/**/*.spec.ts'],
    env: {
      VITE_APP_TITLE: '智购',
      VITE_APP_ENV: 'test',
      VITE_API_BASE_URL: '/api/v1',
      VITE_REQUEST_TIMEOUT_MS: '15000',
      VITE_UPLOAD_TIMEOUT_MS: '60000',
      VITE_SSE_FIRST_EVENT_TIMEOUT_MS: '15000',
      VITE_SSE_HEARTBEAT_TIMEOUT_MS: '30000',
      VITE_ENABLE_MOCK: 'true',
      VITE_USE_REAL_ACCOUNT_API: 'false',
      VITE_USE_REAL_CATEGORY_API: 'false',
      VITE_USE_REAL_PRODUCT_API: 'false',
      VITE_USE_REAL_CART_API: 'false',
      VITE_USE_REAL_CHECKOUT_API: 'false',
      VITE_USE_REAL_ORDER_API: 'false',
      VITE_ENABLE_DEVTOOLS: 'false',
      VITE_RELEASE: 'test',
    },
  },
})
