/**
 * HTTP 错误模型、异常归一化与响应信封解包工具模块。
 * 将 Axios 错误、网络/超时/取消异常以及后端业务错误结构统一转换为标准 ApiError。
 */
import axios, { type AxiosError } from 'axios'
import type { ApiErrorKind, ApiErrorPayload, FieldError } from './types'

/**
 * 前端统一业务 API 错误类。
 * 承载 HTTP 状态码、业务错误码、链路追踪 ID、重试建议秒数及字段级校验错误。
 */
export class ApiError extends Error {
  /** HTTP 状态码（网络层或取消类错误时为 undefined） */
  status?: number
  /** 业务错误码或标准化错误码（如 TIMEOUT、NETWORK、HTTP_500 等） */
  code: string
  /** 链路追踪 ID（来自后端响应或前端生成的 X-Request-Id） */
  traceId?: string
  /** 后端通过 Retry-After 响应头建议的重试等待秒数 */
  retryAfterSeconds?: number
  /** 表单字段级错误映射（字段名 -> 错误提示） */
  fieldErrors: Record<string, string>
  /** 错误大类，用于区分 HTTP 错误、网络断开、超时、取消或协议契约错误 */
  kind: ApiErrorKind

  /**
   * 构造标准 ApiError 实例。
   * @param message 错误提示信息
   * @param opts 可选错误元数据配置
   */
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

/**
 * 将后端返回的字段错误数组转换为以字段名为键的键值映射。
 * @param details 后端返回的结构化字段错误列表
 * @param fallback 兜底的字段错误键值映射
 * @returns 合并后的字段错误映射对象
 */
function detailsToFieldErrors(details?: FieldError[], fallback?: Record<string, string>) {
  const mapped: Record<string, string> = { ...fallback }
  for (const item of details || []) {
    if (item.field) mapped[item.field] = item.message
  }
  return mapped
}

/**
 * 从 Axios 错误响应头中解析 `retry-after` 秒数。
 * @param error Axios 错误对象
 * @returns 可转成有限数值的秒数（此处未限制正数或整数，也不解析 HTTP 日期），否则返回 undefined
 */
function retryAfterSeconds(error: AxiosError): number | undefined {
  const header = error.response?.headers?.['retry-after']
  if (header == null) return undefined
  const asNumber = Number(header)
  return Number.isFinite(asNumber) ? asNumber : undefined
}

/**
 * 判断未知异常是否属于“请求被主动取消”场景。
 * @param error 捕获到的未知错误对象
 * @returns 若为取消错误返回 true，否则返回 false
 */
export function isCancelledError(error: unknown): boolean {
  if (error instanceof ApiError) return error.kind === 'cancelled'
  return axios.isCancel(error) || (error instanceof Error && error.name === 'CanceledError')
}

/**
 * 将任意未知异常归一化为标准的 ApiError 实例。
 * @param error 原始捕获到的异常（可能为 ApiError、AxiosError、普通 Error 或其他值）
 * @returns 归一化后的 ApiError 实例
 */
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

/**
 * 从 Axios 错误对应的请求配置中提取 `X-Request-Id` 请求追踪标识。
 * @param error Axios 错误对象
 * @returns 请求头中的 X-Request-Id 字符串，不存在时返回 undefined
 */
function requestIdFromConfig(error: AxiosError): string | undefined {
  const header = error.config?.headers?.['X-Request-Id']
  return typeof header === 'string' ? header : undefined
}

/**
 * 解包后端统一的响应信封结构 `{ data: T }`。
 * 若响应体为包含 `data` 属性的对象，则返回其 `data` 字段；否则原样返回。
 * @param payload 原始响应体数据
 * @returns 解包后的业务数据
 */
export function unwrapEnvelope<T>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return (payload as { data: T }).data
  }
  return payload as T
}
