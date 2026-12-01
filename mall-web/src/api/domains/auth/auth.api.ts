/**
 * @module api/domains/auth/auth.api
 * 认证授权领域 API，提供登录、注册、令牌刷新、获取当前用户信息与退出登录接口。
 */
import { httpClient } from '@/api/http/client'
import { refreshClient } from '@/api/http/refresh-client'
import type { AuthUser } from '@/types/auth'
import {
  mapAuthMeUser,
  mapAuthSession,
  type AuthSession,
  type AuthSessionDto,
  type LoginRequest,
  type RegisterRequest,
} from './auth.types'

/**
 * 账号密码登录，并将后端会话 DTO 映射为前端认证会话模型。
 *
 * @param payload 登录凭据（账号与密码）
 * @returns 包含用户信息、访问令牌与 CSRF 令牌的认证会话 Promise
 */
export async function login(payload: LoginRequest): Promise<AuthSession> {
  const dto = await httpClient.post<AuthSessionDto, AuthSessionDto>('/auth/login', payload, {
    authMode: 'none',
  })
  return mapAuthSession(dto)
}

/**
 * 注册新用户并自动完成登录，返回认证会话。
 *
 * @param payload 注册请求体（用户名、手机号、密码及协议勾选）
 * @returns 新建用户的认证会话 Promise
 */
export async function register(payload: RegisterRequest): Promise<AuthSession> {
  const dto = await httpClient.post<AuthSessionDto, AuthSessionDto>('/auth/register', payload, {
    authMode: 'none',
  })
  return mapAuthSession(dto)
}

/**
 * 使用 HttpOnly Refresh Cookie 刷新访问令牌，返回最新认证会话。
 *
 * @returns 刷新后的认证会话 Promise
 */
export async function refreshSession(): Promise<AuthSession> {
  const dto = await refreshClient.post<AuthSessionDto, AuthSessionDto>('/auth/refresh')
  return mapAuthSession(dto)
}

/**
 * 获取当前已登录用户的基础认证信息，并映射为前端 `AuthUser` 模型。
 *
 * @param displayName 可选的展示名称覆盖值
 * @returns 当前登录用户对象 Promise
 */
export async function getCurrentUser(displayName?: string): Promise<AuthUser> {
  const dto = await httpClient.get<AuthSessionDto['user'], AuthSessionDto['user']>('/auth/me', {
    authMode: 'required',
  })
  return mapAuthMeUser(dto, displayName)
}

/**
 * 退出当前登录会话，清除服务端 Refresh Cookie。
 *
 * @returns 无返回值 Promise
 */
export function logout() {
  // Cookie + CSRF protected; do not send Bearer. CSRF still attached by interceptors.
  return httpClient.post<void, void>('/auth/logout', undefined, { authMode: 'none' })
}
