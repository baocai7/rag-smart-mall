import { bootstrap } from '@/app/bootstrap'
import { reportError } from '@/app/observability'

bootstrap().catch((error) => {
  reportError(error, { source: 'bootstrap' })
  const root = document.getElementById('app')
  if (root) {
    root.innerHTML =
      '<main style="max-width:560px;margin:72px auto;padding:24px;font-family:system-ui,sans-serif;"><h1>应用未能启动</h1><p>请刷新页面。如果问题持续，请检查本地环境配置后重试。</p></main>'
  }
})
