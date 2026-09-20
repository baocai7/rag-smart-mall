import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'

import { runtimeConfig } from '@/app/runtime-config'
import { installErrorHandler } from '@/app/error-handler'
import { installAuthProvider } from '@/api/http/auth-provider'
import { installHttpInterceptors } from '@/api/http/interceptors'
import { useAuthStore } from '@/stores/auth'
import { readCsrfToken } from '@/utils/csrf'
import App from '@/App.vue'
import router from '@/router'
import '@/assets/styles/base.css'
import '@/assets/styles/prototype-chrome.css'
import '@/assets/styles/c-end-pages.css'

export async function bootstrap() {
  document.title = runtimeConfig.VITE_APP_TITLE

  const app = createApp(App)
  const pinia = createPinia()
  app.use(pinia)
  installErrorHandler(app)

  const auth = useAuthStore()
  installAuthProvider({
    getAccessToken: () => auth.accessToken ?? undefined,
    getCsrfToken: () => readCsrfToken(),
    refresh: () => auth.refreshSession(),
    clearSession: () => auth.logout(),
  })
  installHttpInterceptors()

  // Compile-time flag so production builds can tree-shake the MSW worker.
  if (import.meta.env.VITE_ENABLE_MOCK === 'true') {
    const { startMockWorker } = await import('@/mocks/start')
    await startMockWorker()
  }
  await auth.restoreSession()

  app.use(router)
  await router.isReady()
  app.mount('#app')
}
