/**
 * @module api/http
 * HTTP 客户端兼容出口，统一导出底层请求实例、错误类型与工具函数。
 */
export { httpClient as http } from './http/client'
export { ApiError, isCancelledError, normalizeApiError } from './http/error'
export { delay } from '@/utils/delay'
