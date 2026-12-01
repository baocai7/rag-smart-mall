/**
 * HTTP 传输层通用协议类型定义模块。
 * 定义后端响应信封、页码/游标分页元信息、表单字段错误及统一分页返回结构。
 */

/**
 * 后端统一响应信封结构。
 */
export interface ApiEnvelope<T> {
  /** 业务载荷数据 */
  data: T
  /** 可选扩展元信息 */
  meta?: Record<string, unknown>
  /** 请求链路追踪 ID */
  traceId?: string
}

/**
 * 基于页码的分页元信息。
 */
export interface PageMeta {
  /** 当前页码 */
  page: number
  /** 每页条数 */
  pageSize: number
  /** 总记录数 */
  total: number
  /** 总页数 */
  totalPages: number
}

/**
 * 基于游标的增量分页元信息。
 */
export interface CursorMeta {
  /** 是否存在下一页数据 */
  hasNext: boolean
  /** 下一页游标标识 */
  nextCursor?: string
}

/**
 * 后端参数校验返回的单个字段错误项。
 */
export interface FieldError {
  /** 出错字段名 */
  field: string
  /** 校验错误码 */
  code: string
  /** 人类可读的错误提示 */
  message: string
}

/**
 * 后端错误响应体标准负载结构。
 */
export interface ApiErrorPayload {
  /** 业务错误码 */
  code: string
  /** 错误提示文案 */
  message: string
  /** 链路追踪 ID */
  traceId?: string
  /** 错误发生时间戳 */
  timestamp?: string
  /** 字段级错误详情列表 */
  details?: FieldError[]
  /** 扁平化的字段错误映射 */
  fieldErrors?: Record<string, string>
}

/**
 * 前端归一化错误分类枚举：HTTP 状态异常、网络异常、超时、主动取消或数据契约错误。
 */
export type ApiErrorKind = 'http' | 'network' | 'timeout' | 'cancelled' | 'contract'

/**
 * 通用分页列表返回结构（兼容多种后端分页字段格式与搜索降级提示）。
 */
export interface PageResult<T> {
  /** 当前页数据列表 */
  items: T[]
  /** 标准分页元信息对象 */
  meta?: PageMeta
  /** 总记录数（扁平格式兼容字段） */
  total?: number
  /** 当前页码（扁平格式兼容字段） */
  page?: number
  /** 每页条数（扁平格式兼容字段） */
  size?: number
  /** 搜索纠错或关联推荐词列表 */
  suggest?: string[]
  /** 是否触发了后端检索降级策略 */
  degraded?: boolean
  /** 附加状态提示消息 */
  message?: string
  /** 链路追踪 ID */
  traceId?: string
}
