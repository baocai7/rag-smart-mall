import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '@/stores/auth'

export type ApiErrorBody = {
  code?: string
  message?: string
  traceId?: string
  fieldErrors?: Record<string, string>
}

export class ApiError extends Error {
  code: string
  traceId?: string
  status?: number
  fieldErrors?: Record<string, string>

  constructor(message: string, opts: Partial<ApiError> = {}) {
    super(message)
    this.name = 'ApiError'
    this.code = opts.code || 'UNKNOWN'
    this.traceId = opts.traceId
    this.status = opts.status
    this.fieldErrors = opts.fieldErrors
  }
}

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 15000,
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const auth = useAuthStore()
  if (auth.accessToken) {
    config.headers.Authorization = `Bearer ${auth.accessToken}`
  }
  config.headers['X-Request-Id'] = crypto.randomUUID()
  return config
})

http.interceptors.response.use(
  (res) => {
    // Support both raw data and { data, traceId } envelopes
    const payload = res.data
    if (payload && typeof payload === 'object' && 'data' in payload) {
      return payload.data
    }
    return payload
  },
  (error: AxiosError<ApiErrorBody>) => {
    const status = error.response?.status
    const body = error.response?.data
    throw new ApiError(body?.message || error.message || '请求失败', {
      code: body?.code || `HTTP_${status || 'NETWORK'}`,
      traceId: body?.traceId || (error.config?.headers?.['X-Request-Id'] as string | undefined),
      status,
      fieldErrors: body?.fieldErrors,
    })
  },
)

export function delay(ms = 280) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}
