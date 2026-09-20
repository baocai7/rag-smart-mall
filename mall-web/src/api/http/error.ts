import axios, { type AxiosError } from 'axios'
import type { ApiErrorKind, ApiErrorPayload, FieldError } from './types'

export class ApiError extends Error {
  status?: number
  code: string
  traceId?: string
  retryAfterSeconds?: number
  fieldErrors: Record<string, string>
  kind: ApiErrorKind

  constructor(message: string, opts: Partial<ApiError> = {}) {
    super(message)
    this.name = 'ApiError'
    this.code = opts.code || 'UNKNOWN'
    this.traceId = opts.traceId
    this.status = opts.status
    this.retryAfterSeconds = opts.retryAfterSeconds
    this.fieldErrors = opts.fieldErrors || {}
    this.kind = opts.kind || 'http'
  }
}

function detailsToFieldErrors(details?: FieldError[], fallback?: Record<string, string>) {
  const mapped: Record<string, string> = { ...fallback }
  for (const item of details || []) {
    if (item.field) mapped[item.field] = item.message
  }
  return mapped
}

function retryAfterSeconds(error: AxiosError): number | undefined {
  const header = error.response?.headers?.['retry-after']
  if (header == null) return undefined
  const asNumber = Number(header)
  return Number.isFinite(asNumber) ? asNumber : undefined
}

export function isCancelledError(error: unknown): boolean {
  if (error instanceof ApiError) return error.kind === 'cancelled'
  return axios.isCancel(error) || (error instanceof Error && error.name === 'CanceledError')
}

export function normalizeApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error

  if (axios.isAxiosError(error)) {
    const axiosError = error as AxiosError<ApiErrorPayload>
    if (axios.isCancel(axiosError) || axiosError.code === 'ERR_CANCELED') {
      return new ApiError('请求已取消', {
        code: 'CANCELLED',
        kind: 'cancelled',
        traceId: requestIdFromConfig(axiosError),
      })
    }

    if (axiosError.code === 'ECONNABORTED' || /timeout/i.test(axiosError.message)) {
      return new ApiError('请求超时，请稍后重试', {
        code: 'TIMEOUT',
        kind: 'timeout',
        traceId: requestIdFromConfig(axiosError),
      })
    }

    if (!axiosError.response) {
      return new ApiError('网络异常，请检查连接后重试', {
        code: 'NETWORK',
        kind: 'network',
        traceId: requestIdFromConfig(axiosError),
      })
    }

    const status = axiosError.response.status
    const body = axiosError.response.data
    return new ApiError(body?.message || axiosError.message || '请求失败', {
      code: body?.code || `HTTP_${status}`,
      status,
      kind: 'http',
      traceId: body?.traceId || requestIdFromConfig(axiosError),
      retryAfterSeconds: retryAfterSeconds(axiosError),
      fieldErrors: detailsToFieldErrors(body?.details, body?.fieldErrors),
    })
  }

  if (error instanceof Error) {
    return new ApiError(error.message || '请求失败', { code: 'UNKNOWN', kind: 'contract' })
  }

  return new ApiError('请求失败', { code: 'UNKNOWN', kind: 'contract' })
}

function requestIdFromConfig(error: AxiosError): string | undefined {
  const header = error.config?.headers?.['X-Request-Id']
  return typeof header === 'string' ? header : undefined
}

export function unwrapEnvelope<T>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return (payload as { data: T }).data
  }
  return payload as T
}
