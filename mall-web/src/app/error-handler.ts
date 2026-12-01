import type { App } from 'vue'
import { reportError } from './observability'

/** 捕获 Vue 渲染/生命周期错误和未处理的 Promise 拒绝；仅交给观测层记录，不替代各业务错误 UI。 */
export function installErrorHandler(app: App) {
  app.config.errorHandler = (error, _instance, info) => {
    reportError(error, { info })
  }

  window.addEventListener('unhandledrejection', (event) => {
    reportError(event.reason, { source: 'unhandledrejection' })
  })
}
