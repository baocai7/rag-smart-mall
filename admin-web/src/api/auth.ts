import apiClient from './apiClient'
import { AUTH_ENDPOINTS, AUTH_REQUEST_CONTENT_TYPE } from './endpoints'
import { unwrapEnvelope } from './envelope'
import type { AuthSession, AuthUser, LoginRequest } from '@/types/auth'

/**
 * 认证接口。
 *
 * 路径全部取自 `./endpoints.ts`，请求体解包统一走 `./envelope.ts`。
 * 本文件**不含任何硬编码路径**，后端契约变化时通常无需改动这里。
 *
 * ⚠️ 当前后端尚未提供这些接口（`/v3/api-docs` 的 paths 为 0，`/api/v1/**` 返回 401），
 * 调用会失败并由上层降级处理，属预期行为。
 */
export const authApi = {
  /** 登录：POST /auth/login → AuthSession */
  async login(payload: LoginRequest): Promise<AuthSession> {
    if (!payload.account) throw new Error('账号不能为空')
    if (!payload.password) throw new Error('密码不能为空')

    const raw = await apiClient.post<unknown>(AUTH_ENDPOINTS.login, payload, {
      headers: { 'Content-Type': AUTH_REQUEST_CONTENT_TYPE },
    })
    return unwrapEnvelope<AuthSession>(raw)
  },

  /** 登出：POST /auth/logout */
  async logout(): Promise<void> {
    await apiClient.post<unknown>(AUTH_ENDPOINTS.logout)
  },

  /** 刷新令牌：POST /auth/refresh → AuthSession */
  async refresh(): Promise<AuthSession> {
    const raw = await apiClient.post<unknown>(AUTH_ENDPOINTS.refresh)
    return unwrapEnvelope<AuthSession>(raw)
  },

  /** 获取当前登录用户：GET /auth/me → AuthUser（含 roles，用于菜单过滤） */
  async getCurrentUser(): Promise<AuthUser> {
    const raw = await apiClient.get<unknown>(AUTH_ENDPOINTS.me)
    return unwrapEnvelope<AuthUser>(raw)
  },
}

export default authApi
