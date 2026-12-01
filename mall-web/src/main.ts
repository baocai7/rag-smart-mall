/**
 * 前端应用主入口文件
 * 负责调用应用初始化引导流程（bootstrap），并在启动异常时交给观测层记录并渲染兜底故障提示页面
 */
import { bootstrap } from '@/app/bootstrap'
import { reportError } from '@/app/observability'

/**
 * 启动应用并在初始化失败时记录开发日志和显示故障提示；观测层当前未接入远程上报
 */
bootstrap().catch((error) => {
  reportError(error, { source: 'bootstrap' })
  const root = document.getElementById('app')
  if (root) {
    root.innerHTML =
      '<main style="max-width:560px;margin:72px auto;padding:24px;font-family:system-ui,sans-serif;"><h1>应用未能启动</h1><p>请刷新页面。如果问题持续，请检查本地环境配置后重试。</p></main>'
  }
})
