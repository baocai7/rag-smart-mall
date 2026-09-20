/**
 * 后端接口路径集中定义 —— **后端契约唯一改动点**
 *
 * 约定：
 * - `apiClient` 的 baseURL 来自 `VITE_API_BASE_URL`（默认 `/api/v1`），因此本文件里的路径**不含 `/api/v1` 前缀**。
 * - 路径与 `mall-web`（C 端）保持一致，两端共用同一个后端：`/auth/login|logout|refresh|me`。
 * - 后端接口一旦确定或调整，**只改本文件**，不要在各处散写路径字符串。
 *
 * 当前状态（2026-09-20）：后端尚无任何业务 Controller，`/v3/api-docs` 的 paths 为 0，
 * `/api/v1/**` 由 Spring Security 拒绝（401）。本文件是**预留契约**，不是已联通的接口。
 */

/** 认证相关 */
export const AUTH_ENDPOINTS = {
  /** 登录，返回 AuthSession */
  login: '/auth/login',
  /** 登出 */
  logout: '/auth/logout',
  /** 刷新令牌，返回 AuthSession */
  refresh: '/auth/refresh',
  /** 获取当前登录用户（含角色），返回 AuthUser */
  me: '/auth/me',
} as const

/**
 * 登录 / 登出的请求体编码方式。
 *
 * 来源仓库用的是 `application/x-www-form-urlencoded`（URLSearchParams），
 * C 端 `mall-web` 用的是 JSON。后端契约确定后二选一：
 * - 用 JSON：保持不变（默认）；
 * - 用表单：把 `auth.ts` 里的 body 换成 URLSearchParams，并把此常量改为下表的值。
 */
export const AUTH_REQUEST_CONTENT_TYPE = 'application/json' as const

/** 表单编码时使用（后端若要求 form-urlencoded，把上面常量改成这个值） */
export const FORM_URLENCODED = 'application/x-www-form-urlencoded' as const
