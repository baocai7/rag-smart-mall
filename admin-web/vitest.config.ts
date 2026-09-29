import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

/**
 * 单元测试配置（与 C 端 `mall-web/vitest.config.ts` 同构，便于两端口径一致）。
 *
 * 为什么单独一份配置而不是塞进 `vite.config.ts`：
 * - `vite.config.ts` 里有 `AutoImport` / `Components` 两个 unplugin，它们会在启动时
 *   扫描并重写 `src/auto-imports.d.ts` / `src/components.d.ts`。测试只跑纯逻辑与
 *   少量组件，不需要也不应该触发这些副作用（会污染工作区）。
 * - `vite.config.ts` 还会按 mode 校验 `VITE_ENABLE_MOCK` 并启动 dev server 代理，
 *   这些都与测试无关。
 *
 * 这里只保留测试真正需要的两件东西：`@` 别名 与 `vue()` 插件。
 *
 * ⚠️ 测试里的环境变量在 `test.env` 显式给定，**不读取 `.env.local`**
 * （那是开发者本机的联调开关，不能作为测试前提）。
 */
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  test: {
    environment: 'jsdom',
    /** 不开 globals：测试文件显式 `import { describe, it, expect } from 'vitest'`，
     *  这样 `vue-tsc` 不需要额外的全局类型声明，IDE 里也能正确跳转。 */
    globals: false,
    include: ['tests/unit/**/*.spec.ts', 'tests/component/**/*.spec.ts'],
    env: {
      VITE_APP_TITLE: '智购 · 管理端',
      VITE_APP_ENV: 'test',
      VITE_API_BASE_URL: '/api/v1',
      VITE_REQUEST_TIMEOUT_MS: '15000',
      VITE_UPLOAD_TIMEOUT_MS: '60000',
      /** 管理端的 mock 只影响登录页；测试一律走真实分支，避免掩盖问题 */
      VITE_ENABLE_MOCK: 'false',
      VITE_ENABLE_DEVTOOLS: 'false',
      VITE_RELEASE: 'test',
    },
  },
})
