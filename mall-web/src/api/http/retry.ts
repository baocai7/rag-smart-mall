import type { InternalAxiosRequestConfig } from 'axios'
import type { ApiError } from './error'

const READ_METHODS = new Set(['get', 'head', 'options'])

export function isReadRequest(config?: InternalAxiosRequestConfig) {
  const method = (config?.method || 'get').toLowerCase()
  return READ_METHODS.has(method)
}

export function shouldRetryRequest(config: InternalAxiosRequestConfig | undefined, error: ApiError) {
  if (!config) return false
  const maxRetry = config.retry ?? (isReadRequest(config) ? 1 : 0)
  const used = config.__retryCount ?? 0
  if (used >= maxRetry) return false
  if (!isReadRequest(config)) return false
  if (error.kind === 'cancelled' || error.kind === 'contract') return false
  if (error.kind === 'network' || error.kind === 'timeout') return true
  return error.status === 503 || error.status === 504
}

export function retryDelayMs(config: InternalAxiosRequestConfig, error: ApiError) {
  if (error.retryAfterSeconds && error.retryAfterSeconds > 0) {
    return error.retryAfterSeconds * 1000
  }
  const attempt = (config.__retryCount ?? 0) + 1
  const jitter = Math.floor(Math.random() * 80)
  return 200 * attempt + jitter
}

export function wait(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms)
  })
}
