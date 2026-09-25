/**
 * 后端错误码 → 中文提示映射 —— **错误文案的唯一适配点**。
 *
 * 背景：后端错误信封形如
 * `{ code: 'ERR-007', message: 'Disable the category before deleting it.',
 *    fieldErrors: [], traceId: '...', timestamp: '...' }`，
 * `message` 是**英文**，直接弹出对用户不友好。
 *
 * 两层映射：
 * 1. `BACKEND_MESSAGE_MESSAGES` —— 按后端**原始 message 精确匹配**，覆盖已知具体业务规则（最优先）；
 * 2. `API_ERROR_MESSAGES` —— 按**错误码**给出通用文案（不绑定实体 / 单条规则）。
 *
 * 用法：页面 / 拦截器统一调用 `resolveApiErrorMessage(error, fallback)` 取提示文案。
 * 未命中的码会**回退到后端原始 message**（便于联调排查），再不行才用 `fallback`。
 *
 * 联调实测与枚举核对（2026-09-25，对照后端 `ErrorCode` 枚举）：
 * - `ERR-001` 参数校验失败；`ERR-002` 请求体不可解析（**不是**校验失败）；
 * - `ERR-006` 乐观锁冲突 / 编码重复（`... was changed by another request.` /
 *   `Brand code already exists.`）；
 * - `ERR-007` **通用业务规则违规**，分类与品牌共用，一条码覆盖「需先停用」「有商品引用」
 *   「有在售商品」等多条规则，因此按码只给通用文案，具体规则交由 message 层识别。
 */

/** 业务错误码 → 通用中文提示（按后端 `ErrorCode` 枚举语义，不绑定具体实体 / 规则） */
export const API_ERROR_MESSAGES: Readonly<Record<string, string>> = {
  /** 参数校验失败（如字段缺失、取值越界） */
  'ERR-001': '请求参数校验失败，请检查填写内容后重试',
  /** 请求体不可解析（JSON 语法 / 结构错误），与参数校验失败不同 */
  'ERR-002': '请求内容格式无法解析，请检查提交数据后重试',
  /** 无权限访问该资源 */
  'ERR-003': '当前账号无权限执行该操作',
  /** 未登录 / 登录态失效 */
  'ERR-004': '登录状态已失效，请重新登录',
  /** 资源不存在 */
  'ERR-005': '请求的资源不存在',
  /** 状态冲突：乐观锁版本过期 / 唯一约束（如编码重复）等 */
  'ERR-006': '数据状态已变化，请刷新后重试',
  /** 通用业务规则违规：具体原因见后端 message，此处只给通用兜底 */
  'ERR-007': '当前操作未满足业务规则，请按提示调整后重试',
  /** 触发限流 */
  'ERR-008': '操作过于频繁，请稍后再试',
  /** 依赖服务不可用 */
  'ERR-009': '依赖服务暂不可用，请稍后重试',
  /** 服务器内部错误 */
  'ERR-017': '服务器内部错误，请稍后重试',
  /** 认证 / 授权相关（兼容旧码，非枚举码） */
  'ERR-401': '登录状态已失效，请重新登录',
  'ERR-403': '当前账号无权限执行该操作',
}

/**
 * 后端原始 message（英文，精确匹配）→ 具体中文提示。
 *
 * 优先级**高于**错误码映射：同一码 `ERR-007` / `ERR-006` 下多条业务规则
 * 靠此表区分。key 必须与后端 message 逐字符一致（含末尾句点）。
 */
export const BACKEND_MESSAGE_MESSAGES: Readonly<Record<string, string>> = {
  // —— ERR-007：删除前需先停用 ——
  'Disable the category before deleting it.': '请先停用该分类，再执行删除',
  'Disable the brand before deleting it.': '请先停用该品牌，再执行删除',
  // —— ERR-007：仍有下级 / 引用，无法删除 ——
  'Category cannot be deleted while it has child categories.': '该分类下仍有子分类，无法删除',
  'Category cannot be deleted while it has product references.': '该分类下仍有商品引用，无法删除',
  'Brand cannot be deleted while it has product references.': '该品牌下仍有商品引用，无法删除',
  // —— ERR-007：停用前需先下架在售商品 ——
  'Take all on-sale products off sale before disabling the brand.': '该品牌下仍有在售商品，请先全部下架再停用',
  // —— ERR-006：乐观锁版本过期 ——
  'Category was changed by another request.': '该数据已被其他操作修改，请刷新后重试',
  'Brand was changed by another request.': '该数据已被其他操作修改，请刷新后重试',
  // —— ERR-006：唯一约束（编码重复） ——
  'Brand code already exists.': '编码已存在，请更换后重试',
  'Category code already exists.': '编码已存在，请更换后重试',
}

/** HTTP 状态码 → 中文提示（兜底用，优先级低于业务码与 message 精确匹配） */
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
 * 优先级：后端 message 精确匹配 > 业务码映射 > HTTP 状态码映射 > 后端原始 message > `fallback`。
 * 命中前两层会用 `console.warn` 打印原始编码与英文原文，便于联调排查。
 */
export function resolveApiErrorMessage(error: unknown, fallback: string): string {
  const err = (error ?? {}) as ErrorLike
  const responseData = err.response?.data

  // apiClient 的 assertBusinessSuccess 抛出的 BusinessError 把 code 挂在 error 上；
  // HTTP 4xx/5xx 则从 response.data（信封）里取。
  const code = pickString(responseData?.code) ?? pickString(err.code)
  const backendMessage = pickString(responseData?.message) ?? pickString(err.message)
  const traceId = pickString(responseData?.traceId) ?? pickString(err.traceId)

  // 1) message 精确匹配：同一错误码下的多条业务规则靠它区分，优先级最高
  if (backendMessage && BACKEND_MESSAGE_MESSAGES[backendMessage]) {
    console.warn(
      `[api] 后端原文「${backendMessage}」已中文化` +
        (code ? `；错误码：${code}` : '') +
        (traceId ? `；traceId: ${traceId}` : ''),
    )
    return BACKEND_MESSAGE_MESSAGES[backendMessage]
  }

  // 2) 错误码 → 通用文案
  if (code && API_ERROR_MESSAGES[code]) {
    console.warn(
      `[api] 错误码 ${code} 已中文化；后端原文：${backendMessage ?? '(无)'}` +
        (traceId ? `；traceId: ${traceId}` : ''),
    )
    return API_ERROR_MESSAGES[code]
  }

  // 3) HTTP 状态码
  const status = err.response?.status
  if (typeof status === 'number' && HTTP_ERROR_MESSAGES[status]) {
    return HTTP_ERROR_MESSAGES[status]
  }

  // 4) 保留后端原始 message 作为兜底，便于联调排查
  return backendMessage ?? fallback
}
