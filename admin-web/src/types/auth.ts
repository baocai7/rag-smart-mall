/**
 * 认证与权限契约类型 —— 与 C 端 `mall-web/src/types/auth.ts` 保持一致。
 *
 * 两端共用同一个后端，角色码与用户结构必须同源，否则后端一接就会对不上。
 * 若后端契约调整，**先改这里，再改 `mall-web`**，保持两端同步。
 */

/** 后端管理端角色（对应 PRD 的 R3~R6） */
export type AdminRole = 'CS' | 'OPS' | 'WAREHOUSE' | 'ADMIN'

/** 消费者端角色 */
export type PortalRole = 'CONSUMER'

/** 全部角色 */
export type AppRole = PortalRole | AdminRole

/** 当前登录用户 */
export interface AuthUser {
  id: string
  displayName: string
  account: string
  roles: AppRole[]
  /** 登录域：管理端应为 'admin' */
  realm: 'portal' | 'admin'
}

/** 登录 / 刷新令牌的返回体 */
export interface AuthSession {
  user: AuthUser
  accessToken: string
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
