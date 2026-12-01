/**
 * @module api/domains/auth/auth.types
 * 认证授权领域的请求参数、后端响应 DTO 类型及前端模型映射函数。
 */
import type { AuthUser } from '@/types/auth'

/** 登录请求体 */
export type LoginRequest = {
  /** 用户名或手机号 */
  account: string
  /** 登录密码 */
  password: string
}

/** 注册请求体 */
export type RegisterRequest = {
  /** 用户名 */
  username: string
  /** 手机号码 */
  phone: string
  /** 登录密码 */
  password: string
  /** 是否同意用户服务协议 */
  agree: boolean
}

/** Backend auth success / refresh envelope `data`. */
export type AuthSessionDto = {
  user: {
    id: string
    username: string
    roles: string[]
    permissions: string[]
  }
  accessToken: string
  tokenType?: string
  expiresIn?: number
  csrfToken: string
}

/** 前端认证会话模型 */
export type AuthSession = {
  /** 前端用户实体 */
  user: AuthUser
  /** JWT 访问令牌 */
  accessToken: string
  /** CSRF 校验令牌 */
  csrfToken: string
}

/**
 * 将后端登录/刷新接口返回的 `AuthSessionDto` 映射为前端 `AuthSession` 模型。
 *
 * @param dto 后端返回的认证会话 DTO
 * @param displayName 可选用户展示名称，未传入时回退为用户名
 * @returns 前端认证会话对象
 */
export function mapAuthSession(dto: AuthSessionDto, displayName?: string): AuthSession {
  const username = dto.user.username
  return {
    user: {
      id: dto.user.id,
      account: username,
      displayName: displayName || username,
      roles: ['CONSUMER'],
      realm: 'portal',
    },
    accessToken: dto.accessToken,
    csrfToken: dto.csrfToken,
  }
}

/**
 * 将 `/auth/me` 返回的用户 DTO 映射为前端 `AuthUser` 模型。
 *
 * @param dto 后端返回的用户信息片段
 * @param displayName 可选用户展示名称，未传入时回退为用户名
 * @returns 前端用户信息对象
 */
export function mapAuthMeUser(
  dto: AuthSessionDto['user'],
  displayName?: string,
): AuthUser {
  return {
    id: dto.id,
    account: dto.username,
    displayName: displayName || dto.username,
    roles: ['CONSUMER'],
    realm: 'portal',
  }
}
