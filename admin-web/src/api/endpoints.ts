/**
 * 后端接口路径集中定义 —— **后端契约唯一改动点**
 *
 * 约定：
 * - `apiClient` 的 baseURL 来自 `VITE_API_BASE_URL`（默认 `/api/v1`），
 *   因此本文件里的路径**不含 `/api/v1` 前缀**。
 * - 后端接口一旦调整，**只改本文件**，不要在各处散写路径字符串。
 * - 携带路径参数 / 查询串的接口用工厂函数生成，保证拼接与编码只出现在这一处。
 * - 统一信封与业务码判定见 `./apiClient.ts`，解包见 `./envelope.ts`。
 */

/** 认证相关 */
export const AUTH_ENDPOINTS = {
  /** 登录：请求体 `{ account, password }`，返回 `AuthSessionResponse` */
  login: '/auth/login',
  /** 登出：无请求体，成功 `data` 为 `null` */
  logout: '/auth/logout',
  /** 刷新令牌：无请求体，返回 `AuthSessionResponse` */
  refresh: '/auth/refresh',
  /** 获取当前登录用户（含 roles / permissions），返回 `AuthUserResponse` */
  me: '/auth/me',
} as const

/**
 * 认证接口的请求体编码方式。
 *
 * 后端契约（`POST /auth/login`）为 JSON 请求体 `{ account, password }`，
 * 因此固定为 `application/json`。
 */
export const AUTH_REQUEST_CONTENT_TYPE = 'application/json' as const

/**
 * 管理端 —— 商品分类。
 *
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`，
 * 调用方需保证当前用户 `permissions` 含 `catalog:manage`（HTTP 层为 `.authenticated()`）。
 */
export const ADMIN_CATEGORY_ENDPOINTS = {
  /** 列表：GET /admin/categories → AdminCategoryResponse[] */
  list: '/admin/categories',
  /** 新增：POST /admin/categories，请求体 `{ code, name, parentId?, sort? }` */
  create: '/admin/categories',
  /** 编辑：PATCH /admin/categories/{id}，请求体 `{ name?, parentId?, sort?, version? }` */
  update: (id: string) => `/admin/categories/${encodeURIComponent(id)}`,
  /** 启用 / 停用：PATCH /admin/categories/{id}/status，请求体 `{ enabled, version }` */
  updateStatus: (id: string) => `/admin/categories/${encodeURIComponent(id)}/status`,
  /** 删除：DELETE /admin/categories/{id}?version=N，成功 **204 无响应体** */
  remove: (id: string, version: number) =>
    `/admin/categories/${encodeURIComponent(id)}?version=${version}`,
} as const

/**
 * 管理端 —— 品牌。
 *
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`，
 * 调用方需保证当前用户 `permissions` 含 `catalog:manage`（HTTP 层为 `.authenticated()`）。
 *
 * 与分类接口同构：完整提供列表 / 新增 / 编辑 / 启停 / 删除，写操作均带乐观锁版本校验。
 */
export const ADMIN_BRAND_ENDPOINTS = {
  /** 列表：GET /admin/brands → AdminBrandResponse[] */
  list: '/admin/brands',
  /** 新增：POST /admin/brands，请求体 `{ code, name, description?, sort? }` */
  create: '/admin/brands',
  /** 编辑：PATCH /admin/brands/{id}，请求体 `{ name?, description?, sort?, version? }` */
  update: (brandId: string) => `/admin/brands/${encodeURIComponent(brandId)}`,
  /** 启用 / 停用：PATCH /admin/brands/{id}/status，请求体 `{ enabled, version }` */
  updateStatus: (brandId: string) => `/admin/brands/${encodeURIComponent(brandId)}/status`,
  /** 删除：DELETE /admin/brands/{id}?version=N，成功 **204 无响应体** */
  remove: (brandId: string, version: number) =>
    `/admin/brands/${encodeURIComponent(brandId)}?version=${version}`,
} as const

/**
 * 管理端 —— 属性。
 *
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`，
 * 调用方需保证当前用户 `permissions` 含 `catalog:manage`（HTTP 层为 `.authenticated()`）。
 *
 * ⚠️ 实测（对照后端控制器）：**只有两个 GET**，暂无新增 / 编辑 / 删除接口，
 * 因此属性页面为**只读**。参考数据来自 `mall_attribute`（全局属性字典）
 * 与 `mall_category_attribute`（分类维度属性模板）。
 */
export const ADMIN_ATTRIBUTE_ENDPOINTS = {
  /** 全局属性字典列表：GET /admin/attributes → AdminAttributeResponse[] */
  list: '/admin/attributes',
  /** 指定分类的属性模板：GET /admin/categories/{categoryId}/attributes → CategoryAttributeResponse[] */
  listByCategory: (categoryId: string) =>
    `/admin/categories/${encodeURIComponent(categoryId)}/attributes`,
} as const

/** 管理端 —— 用户角色 */
export const ADMIN_USER_ENDPOINTS = {
  /** 覆盖用户角色：PUT /admin/users/{userId}/roles，请求体 `{ roleCodes: string[] }` */
  replaceRoles: (userId: string) => `/admin/users/${encodeURIComponent(userId)}/roles`,
} as const
