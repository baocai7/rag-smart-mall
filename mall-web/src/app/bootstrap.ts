import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'

import { runtimeConfig } from '@/app/runtime-config'
import { installErrorHandler } from '@/app/error-handler'
import { installAuthProvider } from '@/api/http/auth-provider'
import { installHttpInterceptors } from '@/api/http/interceptors'
import { useAuthStore } from '@/stores/auth'
import App from '@/App.vue'
import router from '@/router'
import '@/assets/styles/base.css'
import '@/assets/styles/prototype-chrome.css'
import '@/assets/styles/c-end-pages.css'

/** 先装配 Pinia、错误处理和 HTTP 认证提供者，再按开关启动 Mock、恢复会话，最后等待首个路由后挂载。 */
export async function bootstrap() {
  document.title = runtimeConfig.VITE_APP_TITLE

  const app = createApp(App)
  const pinia = createPinia()
  app.use(pinia)
  installErrorHandler(app)

  const auth = useAuthStore()
  installAuthProvider({
    getAccessToken: () => auth.accessToken ?? undefined,
    getCsrfToken: () => auth.csrfToken ?? undefined,
    refresh: () => auth.refreshSession(),
    clearSession: () => {
      void auth.logout()
    },
  })
  installHttpInterceptors()

  // Compile-time flag so production builds can tree-shake the MSW worker.
  if (import.meta.env.VITE_ENABLE_MOCK === 'true') {
    const { startMockWorker } = await import('@/mocks/start')
    await startMockWorker()
  }
  // 路由鉴权依赖恢复后的登录态；启动恢复失败的清理策略由 auth store 承担。
  await auth.restoreSession()

  app.use(router)
  await router.isReady()
  app.mount('#app')
}
