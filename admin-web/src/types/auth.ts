/**
 * 认证与权限契约类型。
 *
 * ⚠️ 本文件是**后端真实契约**（`/api/v1`）在前端的类型映射点：
 * - 后端 DTO（`AuthUserResponse` / `AuthSessionResponse`）字段名与后端一一对应；
 * - 界面模型（`AuthUser`）由 `toAuthUser()` 映射得到，供 store / 组件使用。
 * 后端契约调整时优先改这里，再同步 `mall-web`（C 端）。
 */

/** 后端管理端角色（对应 PRD 的 R3~R6） */
export type AdminRole = 'ADMIN' | 'OPS' | 'WAREHOUSE' | 'CS'

/** 消费者端角色 */
export type PortalRole = 'CONSUMER'

/** 全部角色（后端下发的是普通 string[]，此处仅作联合类型收窄） */
export type AppRole = PortalRole | AdminRole

/** 后端 `GET /auth/me` 的返回体（`data` 部分） */
export interface AuthUserResponse {
  id: string
  username: string
  roles: string[]
  permissions: string[]
}

/**
 * 后端登录 / 刷新令牌的返回体（`data` 部分）。
 * `POST /auth/login`、`POST /auth/refresh` 结构一致。
 */
export interface AuthSessionResponse {
  user: AuthUserResponse
  accessToken: string
  /** 固定为 `'Bearer'` */
  tokenType: string
  /** accessToken 有效期（秒） */
  expiresIn: number
  /** 后端当前已禁用 CSRF，该字段仅作契约保留 */
  csrfToken: string
}

/**
 * 界面层用户模型。
 *
 * 字段全部来自真实 DTO —— 后端不下发昵称 / 头像 / 登录域，
 * 因此这里不再保留 `displayName` / `account` / `realm` 等臆造字段。
 */
export interface AuthUser {
  id: string
  username: string
  roles: AppRole[]
  permissions: string[]
}

/** 后端 DTO → 界面模型 */
export function toAuthUser(dto: AuthUserResponse): AuthUser {
  return {
    id: dto.id,
    username: dto.username,
    // 后端下发的是普通 string[]，这里按联合类型收窄；未知角色不会命中菜单角色判定
    roles: (dto.roles ?? []) as AppRole[],
    permissions: dto.permissions ?? [],
  }
}

/** 登录请求体 */
export interface LoginRequest {
  account: string
  password: string
}

/** 后端下发的菜单项（含可见角色） */
export interface MenuItem {
  path: string
  title: string
  roles: AdminRole[]
  children?: MenuItem[]
}

/** 判断角色数组里是否含任一管理端角色 */
export function hasAnyAdminRole(roles: readonly AppRole[], allowed: readonly AdminRole[]): boolean {
  return roles.some((role) => (allowed as readonly string[]).includes(role))
}
