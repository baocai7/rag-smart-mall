/**
 * HTTP 客户端基础设施统一出口。
 * 聚合导出请求实例、错误模型、取消注册表、认证提供者、拦截器安装函数及通用分页/错误类型。
 */
export { httpClient } from './client'
export { refreshClient } from './refresh-client'
export { ApiError, isCancelledError, normalizeApiError, unwrapEnvelope } from './error'
export { cancelRegistry } from './cancel-registry'
export { installAuthProvider, getAuthProvider, createRefreshCoordinator } from './auth-provider'
export type { AuthProvider } from './auth-provider'
export { installHttpInterceptors } from './interceptors'
export type {
  ApiEnvelope,
  ApiErrorKind,
  ApiErrorPayload,
  CursorMeta,
  FieldError,
  PageMeta,
  PageResult,
} from './types'
