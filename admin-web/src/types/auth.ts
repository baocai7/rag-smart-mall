/**
 * 认证与权限契约类型。
 *
 * ⚠️ 本文件是**后端真实契约**（`/api/v1`）在前端的类型映射点：
 * - 后端 DTO（`AuthUserResponse` / `AuthSessionResponse`）字段名与后端一一对应；
 * - 界面模型（`AuthUser`）由 `toAuthUser()` 映射得到，供 store / 组件使用。
 * 后端契约调整时优先改这里，再同步 `mall-web`（C 端）。
 *
 * 角色码取自后端 `sys_role` 表**实测**（2026-09-24 联调）：
 * `CUSTOMER` / `CUSTOMER_SERVICE` / `PRODUCT_OPERATOR` / `FULFILLMENT_OPERATOR` / `PLATFORM_ADMIN`。
 */

/**
 * 后端管理端角色（对应 PRD 的 R3~R6）——与 `sys_role` 表实测一致。
 * - `CUSTOMER_SERVICE`     客服（对话接管，对应 R3）
 * - `PRODUCT_OPERATOR`     商品内容运营（对应 R4）
 * - `FULFILLMENT_OPERATOR` 仓储履约（对应 R5）
 * - `PLATFORM_ADMIN`       平台管理员（对应 R6）
 */
export type AdminRole =
  | 'CUSTOMER_SERVICE'
  | 'PRODUCT_OPERATOR'
  | 'FULFILLMENT_OPERATOR'
  | 'PLATFORM_ADMIN'

/** 消费者端角色 */
export type CustomerRole = 'CUSTOMER'

/** 全部角色（后端下发的是普通 string[]，此处仅作联合类型收窄） */
export type AppRole = CustomerRole | AdminRole

/**
 * 4 个管理端角色码（**不含** `CUSTOMER`）。
 *
 * ⚠️ 实测 `/auth/me` 对平台管理员返回 `roles: ["CUSTOMER","PLATFORM_ADMIN"]`
 * —— 即**管理端账号也会同时带 `CUSTOMER`**，因此「是否管理端角色」
 * 必须用 `ADMIN_ROLES` 做 `some` 判定，**不能**用单一 `=== 'ADMIN'`。
 */
export const ADMIN_ROLES: readonly AdminRole[] = [
  'CUSTOMER_SERVICE',
  'PRODUCT_OPERATOR',
  'FULFILLMENT_OPERATOR',
  'PLATFORM_ADMIN',
]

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
 *
 * ⚠️ 实测：
 * - `POST /auth/login` 返回的 `permissions` **恒为空数组**，完整权限码只在 `GET /auth/me` 下发
 *   —— 所以权限必须以 `/auth/me` 为准（见 `stores/permission.ts` 的 `loadFromServer()`）。
 * - `expiresIn` 约 `899` 秒；`tokenType` 为 `'Bearer'`。
 */
export interface AuthSessionResponse {
  user: AuthUserResponse
  accessToken: string
  /** 固定为 `'Bearer'` */
  tokenType: string
  /** accessToken 有效期（秒），实测约 899 */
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

/** 判断角色数组里是否含任一管理端角色（命中 `ADMIN_ROLES` 任意一个即为管理端） */
export function isAdminRole(roles: readonly AppRole[]): boolean {
  return hasAnyAdminRole(roles, ADMIN_ROLES)
}
