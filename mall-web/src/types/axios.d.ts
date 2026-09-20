import 'axios'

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
