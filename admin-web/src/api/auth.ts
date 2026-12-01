import apiClient from './apiClient'
import { AUTH_ENDPOINTS, AUTH_REQUEST_CONTENT_TYPE } from './endpoints'
import { unwrapEnvelope } from './envelope'
import type { AuthSessionResponse, AuthUserResponse, LoginRequest } from '@/types/auth'

/**
 * 认证接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应解包统一走 `./envelope.ts`。
 * 本文件**不含任何硬编码路径**。
 *
 * 后端契约（`/api/v1`）：
 * - `POST /auth/login`  请求体 `{ account, password }` → `AuthSessionResponse`
 * - `POST /auth/refresh` 无请求体 → `AuthSessionResponse`
 * - `POST /auth/logout` 无请求体 → `data: null`
 * - `GET  /auth/me` → `AuthUserResponse`
 *
 * 本模块不单独处理 CSRF；共享 apiClient 会尝试附加 X-CSRF-Token，服务端是否校验需看其配置。
 */
export const authApi = {
  /** 登录：POST /auth/login → AuthSessionResponse */
  async login(payload: LoginRequest): Promise<AuthSessionResponse> {
    if (!payload.account) throw new Error('账号不能为空')
    if (!payload.password) throw new Error('密码不能为空')

    const raw = await apiClient.post<unknown>(AUTH_ENDPOINTS.login, payload, {
      headers: { 'Content-Type': AUTH_REQUEST_CONTENT_TYPE },
    })
    return unwrapEnvelope<AuthSessionResponse>(raw)
  },

  /** 登出：POST /auth/logout（成功可能返回空体，拦截器已放过） */
  async logout(): Promise<void> {
    await apiClient.post<unknown>(AUTH_ENDPOINTS.logout)
  },

  /** 刷新令牌：POST /auth/refresh → AuthSessionResponse */
  async refresh(): Promise<AuthSessionResponse> {
    const raw = await apiClient.post<unknown>(AUTH_ENDPOINTS.refresh)
    return unwrapEnvelope<AuthSessionResponse>(raw)
  },

  /** 获取当前登录用户：GET /auth/me → AuthUserResponse（含 roles / permissions） */
  async getCurrentUser(): Promise<AuthUserResponse> {
    const raw = await apiClient.get<unknown>(AUTH_ENDPOINTS.me)
    return unwrapEnvelope<AuthUserResponse>(raw)
  },
}

export default authApi
