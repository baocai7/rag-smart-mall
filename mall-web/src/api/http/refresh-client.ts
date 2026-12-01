/**
 * 独立的令牌刷新专用 HTTP 客户端模块。
 * 与主业务 `httpClient` 隔离，避免刷新请求自身触发 401 刷新拦截器导致死循环。
 */
import axios from 'axios'
import { runtimeConfig } from '@/app/runtime-config'
import { getAuthProviderOrNull } from './auth-provider'
import { unwrapEnvelope } from './error'

/** 专用于调用 `/auth/refresh` 等刷新接口的 Axios 实例（携带 Cookie 凭证） */
export const refreshClient = axios.create({
  baseURL: runtimeConfig.VITE_API_BASE_URL,
  timeout: runtimeConfig.VITE_REQUEST_TIMEOUT_MS,
  withCredentials: true,
})

/**
 * 从浏览器 `document.cookie` 中读取 `smart_mall_csrf` CSRF 令牌值。
 * @returns 解码后的 CSRF 令牌字符串；在非浏览器环境或不存在时返回 undefined
 */
export function readCsrfCookie(): string | undefined {
  if (typeof document === 'undefined') return undefined
  const cookie = document.cookie.split(';').map((part) => part.trim())
    .find((part) => part.startsWith('smart_mall_csrf='))
  if (!cookie) return undefined
  try { return decodeURIComponent(cookie.slice('smart_mall_csrf='.length)) || undefined }
  catch { return undefined }
}

/**
 * 刷新客户端请求拦截器：优先从认证提供者获取 CSRF Token，兜底从 Cookie 读取并写入 `X-CSRF-Token` 请求头。
 */
refreshClient.interceptors.request.use((config) => {
  const csrf = getAuthProviderOrNull()?.getCsrfToken() || readCsrfCookie()
  if (csrf) {
    config.headers['X-CSRF-Token'] = csrf
  }
  return config
})

/**
 * 刷新客户端响应拦截器：成功时解包 `{ data }` 响应信封，失败时直接透传拒绝以便协调器统一处理。
 */
refreshClient.interceptors.response.use(
  (res) => unwrapEnvelope(res.data),
  (error) => Promise.reject(error),
)
