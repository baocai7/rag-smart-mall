/** 仅 Mock 开关启用且非 staging/production 时动态启动 Service Worker；未处理请求直接放行，放行不代表后端一定可用。 */
import { runtimeConfig } from '@/app/runtime-config'

export async function startMockWorker() {
  if (!runtimeConfig.VITE_ENABLE_MOCK) return
  if (runtimeConfig.VITE_APP_ENV === 'staging' || runtimeConfig.VITE_APP_ENV === 'production') {
    throw new Error('Mock worker must not start in staging or production')
  }
  const { worker } = await import('@/mocks/browser')
  await worker.start({
    onUnhandledRequest: 'bypass',
    serviceWorker: { url: '/mockServiceWorker.js' },
  })
}
