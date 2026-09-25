/**
 * 后端错误码 → 中文提示映射 —— **错误文案的唯一适配点**。
 *
 * 背景：后端错误信封形如
 * `{ code: 'ERR-007', message: 'Disable the category before deleting it.',
 *    fieldErrors: [], traceId: '...', timestamp: '...' }`，
 * `message` 是**英文**，直接弹出对用户不友好。
 *
 * 用法：页面 / 拦截器统一调用 `resolveApiErrorMessage(error, fallback)` 取提示文案。
 * 未命中的码会**回退到后端原始 message**（便于联调排查），再不行才用 `fallback`。
 *
 * 联调实测（2026-09-24）：
 * - `ERR-002` 请求参数校验失败（实测：`version` 传了非法值）
 * - `ERR-006` 乐观锁版本冲突（`Category was changed by another request.`）
 * - `ERR-007` 需先停用（`Disable the category before deleting it.`）
 */

/** 业务错误码 → 中文提示（按需补充） */
export const API_ERROR_MESSAGES: Readonly<Record<string, string>> = {
  /** 请求参数校验失败 */
  'ERR-002': '请求参数校验失败，请检查填写内容后重试',
  /** 乐观锁版本冲突：目标数据已被其他请求修改 */
  'ERR-006': '该数据已被其他操作修改，请刷新后重试',
  /** 删除前置条件未满足：需先停用 */
  'ERR-007': '请先停用该分类，再执行删除',
  /** 认证 / 授权相关 */
  'ERR-401': '登录状态已失效，请重新登录',
  'ERR-403': '当前账号无权限执行该操作',
}

/** HTTP 状态码 → 中文提示（兜底用，优先级低于业务码） */
export const HTTP_ERROR_MESSAGES: Readonly<Record<number, string>> = {
  400: '请求参数错误',
  401: '登录状态已失效，请重新登录',
  403: '当前账号无权限执行该操作',
  404: '请求的资源不存在',
  409: '数据冲突，请刷新后重试',
  429: '操作过于频繁，请稍后再试',
  500: '服务器内部错误，请稍后重试',
  502: '网关错误',
  503: '服务暂不可用',
  504: '网关超时',
}

/** 兼容读取 axios 错误 / apiClient 业务错误的形状 */
interface ErrorLike {
  code?: unknown
  message?: unknown
  traceId?: unknown
  response?: {
    status?: number
    data?: { code?: unknown; message?: unknown; traceId?: unknown }
  }
}

function pickString(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined
}

/**
 * 解析错误为中文提示。
 *
 * 优先级：业务码映射 > HTTP 状态码映射 > 后端原始 message > `fallback`。
 * 命中后会用 `console.warn` 打印原始编码与英文原文，便于联调排查。
 */
export function resolveApiErrorMessage(error: unknown, fallback: string): string {
  const err = (error ?? {}) as ErrorLike
  const responseData = err.response?.data

  // apiClient 的 assertBusinessSuccess 抛出的 BusinessError 把 code 挂在 error 上；
  // HTTP 4xx/5xx 则从 response.data（信封）里取。
  const code = pickString(responseData?.code) ?? pickString(err.code)
  const backendMessage = pickString(responseData?.message) ?? pickString(err.message)
  const traceId = pickString(responseData?.traceId) ?? pickString(err.traceId)

  if (code && API_ERROR_MESSAGES[code]) {
    console.warn(
      `[api] 错误码 ${code} 已中文化；后端原文：${backendMessage ?? '(无)'}` +
        (traceId ? `；traceId: ${traceId}` : ''),
    )
    return API_ERROR_MESSAGES[code]
  }

  const status = err.response?.status
  if (typeof status === 'number' && HTTP_ERROR_MESSAGES[status]) {
    return HTTP_ERROR_MESSAGES[status]
  }

  // 保留后端原始 message 作为兜底，便于联调排查
  return backendMessage ?? fallback
}
