/**
 * HTTP 请求重试策略与退避延迟计算模块。
 * 仅对幂等读请求在网络错误、超时或 503/504 瞬时故障时执行有限次数的退避重试。
 */
import type { InternalAxiosRequestConfig } from 'axios'
import type { ApiError } from './error'

/** 允许自动重试的幂等 HTTP 只读方法集合 */
const READ_METHODS = new Set(['get', 'head', 'options'])

/**
 * 判断请求是否属于只读方法（GET / HEAD / OPTIONS）。
 * @param config Axios 请求配置对象
 * @returns 为只读方法返回 true，否则返回 false
 */
export function isReadRequest(config?: InternalAxiosRequestConfig) {
  const method = (config?.method || 'get').toLowerCase()
  return READ_METHODS.has(method)
}

/**
 * 判断失败的请求是否满足自动重试条件。
 * 仅当未超出最大重试次数、属于只读方法、非取消/契约错误，且为网络/超时或 503/504 状态码时返回 true。
 * @param config Axios 请求配置对象
 * @param error 归一化后的 ApiError 对象
 * @returns 是否应当发起下一次重试
 */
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

/**
 * 计算下一次重试前的等待毫秒数。
 * 优先尊重服务端的 `Retry-After` 响应头，否则按线性退避叠加随机抖动计算。
 * @param config Axios 请求配置对象
 * @param error 归一化后的 ApiError 对象
 * @returns 等待时间（毫秒）
 */
export function retryDelayMs(config: InternalAxiosRequestConfig, error: ApiError) {
  if (error.retryAfterSeconds && error.retryAfterSeconds > 0) {
    return error.retryAfterSeconds * 1000
  }
  const attempt = (config.__retryCount ?? 0) + 1
  const jitter = Math.floor(Math.random() * 80)
  return 200 * attempt + jitter
}

/**
 * 异步等待指定毫秒数。
 * @param ms 延迟时长（毫秒）
 * @returns 在指定时长后兑现的 Promise
 */
export function wait(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms)
  })
}
