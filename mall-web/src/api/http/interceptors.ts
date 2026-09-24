import axios, { type InternalAxiosRequestConfig } from 'axios'
import { httpClient } from './client'
import { cancelRegistry } from './cancel-registry'
import { ApiError, normalizeApiError, unwrapEnvelope } from './error'
import { getAuthProvider, refreshCoordinator } from './auth-provider'
import { retryDelayMs, shouldRetryRequest, wait } from './retry'

function requestId(): string {
  return crypto.randomUUID()
}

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

function releaseCancel(config?: InternalAxiosRequestConfig) {
  if (config?.requestKey && config.__cancelController) {
    cancelRegistry.release(config.requestKey, config.__cancelController)
  }
}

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

export function installHttpInterceptors() {
  // Side-effect import installs interceptors once on httpClient.
}
