import type { App } from 'vue'
import { reportError } from './observability'

export function installErrorHandler(app: App) {
  app.config.errorHandler = (error, _instance, info) => {
    reportError(error, { info })
  }

  window.addEventListener('unhandledrejection', (event) => {
    reportError(event.reason, { source: 'unhandledrejection' })
  })
}
