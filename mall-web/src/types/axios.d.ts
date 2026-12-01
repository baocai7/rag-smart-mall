import 'axios'

/** 手写 Axios 配置扩展；取消、刷新重放与重试内部标记由拦截器维护，不作为业务请求体发送。 */
declare module 'axios' {
  interface AxiosRequestConfig {
    /** Axios already uses `auth` for basic credentials. */
    authMode?: 'required' | 'optional' | 'none'
    cancelPrevious?: boolean
    requestKey?: string
    retry?: 0 | 1
    idempotencyKey?: string
    suppressGlobalError?: boolean
    _retryAfterRefresh?: boolean
    __retryCount?: number
    __cancelController?: AbortController
  }
}
