/**
 * 主业务 HTTP 客户端请求与响应拦截器模块。
 * 负责自动注入请求 ID、Bearer Token、CSRF Token、幂等键、重复请求取消、401 并发无感刷新及读请求自动重试。
 */
import axios, { type InternalAxiosRequestConfig } from 'axios'
import { httpClient } from './client'
import { cancelRegistry } from './cancel-registry'
import { ApiError, normalizeApiError, unwrapEnvelope } from './error'
import { getAuthProvider, refreshCoordinator } from './auth-provider'
import { retryDelayMs, shouldRetryRequest, wait } from './retry'

/**
 * 生成全局唯一的请求链路追踪 ID（UUID v4）。
 * @returns 随机生成的请求 ID 字符串
 */
function requestId(): string {
  return crypto.randomUUID()
}

/**
 * 为请求配置附加鉴权头（Authorization）与 CSRF 防护头（X-CSRF-Token）。
 * @param config Axios 内部请求配置对象
 */
function attachAuth(config: InternalAxiosRequestConfig) {
  const mode = config.authMode ?? 'optional'
  const auth = getAuthProvider()
  const method = (config.method || 'get').toLowerCase()

  if (mode !== 'none') {
    const token = auth.getAccessToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
  }

  // CSRF is independent of Bearer: logout/refresh rely on cookies + double-submit.
  if (method !== 'get' && method !== 'head') {
    const csrf = auth.getCsrfToken()
    if (csrf) {
      config.headers['X-CSRF-Token'] = csrf
    }
  }
}

/**
 * 释放当前请求在取消注册表中持有的 AbortController 引用。
 * @param config Axios 内部请求配置对象
 */
function releaseCancel(config?: InternalAxiosRequestConfig) {
  if (config?.requestKey && config.__cancelController) {
    cancelRegistry.release(config.requestKey, config.__cancelController)
  }
}

/**
 * 注册请求拦截器：
 * 1. 注入 `X-Request-Id` 与鉴权/CSRF 头；
 * 2. 若配置了 `idempotencyKey` 则写入 `Idempotency-Key`；
 * 3. 若配置了 `cancelPrevious` 且存在 `requestKey`，自动取消同 key 的在途旧请求并桥接外部 signal。
 */
httpClient.interceptors.request.use((config) => {
  if (!config.headers['X-Request-Id']) {
    config.headers['X-Request-Id'] = requestId()
  }

  attachAuth(config)

  if (config.idempotencyKey) {
    config.headers['Idempotency-Key'] = config.idempotencyKey
  }

  if (config.cancelPrevious && config.requestKey) {
    const controller = cancelRegistry.replace(config.requestKey)
    config.__cancelController = controller
    const existing = config.signal
    if (existing?.aborted) {
      controller.abort()
    } else if (existing && typeof existing.addEventListener === 'function') {
      existing.addEventListener('abort', () => controller.abort())
    }
    config.signal = controller.signal
  }

  return config
})

/**
 * 注册响应拦截器：
 * - 成功时释放取消控制器并自动解包 `{ data }` 响应信封；
 * - 失败时释放取消控制器并统一归一化错误，按需执行 401 单飞刷新重放或幂等读请求退避重试。
 */
httpClient.interceptors.response.use(
  (res) => {
    releaseCancel(res.config)
    return unwrapEnvelope(res.data)
  },
  async (error: unknown) => {
    if (axios.isAxiosError(error)) {
      releaseCancel(error.config)
    }

    if (!axios.isAxiosError(error) || !error.config) {
      throw normalizeApiError(error)
    }

    const config = error.config
    const normalized = normalizeApiError(error)
    if (normalized.kind === 'cancelled') throw normalized

    const canRefresh =
      normalized.status === 401 &&
      !config._retryAfterRefresh &&
      config.authMode !== 'none'

    if (canRefresh) {
      try {
        await refreshCoordinator.run(() => getAuthProvider().refresh())
        config._retryAfterRefresh = true
        return httpClient.request(config)
      } catch {
        getAuthProvider().clearSession()
        throw new ApiError('登录已过期，请重新登录', {
          code: 'AUTH_SESSION_EXPIRED',
          status: 401,
          kind: 'http',
          traceId: normalized.traceId,
        })
      }
    }

    if (shouldRetryRequest(config, normalized)) {
      config.__retryCount = (config.__retryCount ?? 0) + 1
      await wait(retryDelayMs(config, normalized))
      return httpClient.request(config)
    }

    throw normalized
  },
)

/**
 * 显式安装 HTTP 拦截器的钩子函数。
 * 实际拦截器通过模块副作用在首次导入时即注册到 `httpClient` 上，调用该函数用于保证导入不被 Tree-Shaking 移除。
 */
export function installHttpInterceptors() {
  // Side-effect import installs interceptors once on httpClient.
}
