import axios from 'axios'
import { runtimeConfig } from '@/app/runtime-config'
import { getAuthProviderOrNull } from './auth-provider'
import { unwrapEnvelope } from './error'

export const refreshClient = axios.create({
  baseURL: runtimeConfig.VITE_API_BASE_URL,
  timeout: runtimeConfig.VITE_REQUEST_TIMEOUT_MS,
  withCredentials: true,
})

export function readCsrfCookie(): string | undefined {
  if (typeof document === 'undefined') return undefined
  const cookie = document.cookie.split(';').map((part) => part.trim())
    .find((part) => part.startsWith('smart_mall_csrf='))
  if (!cookie) return undefined
  try { return decodeURIComponent(cookie.slice('smart_mall_csrf='.length)) || undefined }
  catch { return undefined }
}

refreshClient.interceptors.request.use((config) => {
  const csrf = getAuthProviderOrNull()?.getCsrfToken() || readCsrfCookie()
  if (csrf) {
    config.headers['X-CSRF-Token'] = csrf
  }
  return config
})

refreshClient.interceptors.response.use(
  (res) => unwrapEnvelope(res.data),
  (error) => Promise.reject(error),
)
