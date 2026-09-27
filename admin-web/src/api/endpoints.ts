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
 * 已开放的能力（对照后端控制器实测，2026-09-27）：
 * - `GET  /admin/attributes`                         全局属性字典
 * - `POST /admin/attributes`                         新增属性
 * - `GET  /admin/categories/{categoryId}/attributes` 分类属性模板
 * - `POST /admin/categories/{categoryId}/attributes` 把属性绑定到分类
 *
 * ⚠️ **没有**编辑 / 删除属性，也**没有**解绑接口，故页面对应操作不提供。
 */
export const ADMIN_ATTRIBUTE_ENDPOINTS = {
  /** 全局属性字典列表：GET /admin/attributes → AdminAttributeResponse[] */
  list: '/admin/attributes',
  /**
   * 新增属性：POST /admin/attributes
   * 请求体 `{ code, name, valueType, unit?, options? }`，成功 **201** + `Location` 头。
   * `valueType ∈ TEXT|NUMBER|BOOLEAN|OPTION`；仅 `OPTION` 允许且必须提供 `options`。
   */
  create: '/admin/attributes',
  /** 指定分类的属性模板：GET /admin/categories/{categoryId}/attributes → CategoryAttributeResponse[] */
  listByCategory: (categoryId: string) =>
    `/admin/categories/${encodeURIComponent(categoryId)}/attributes`,
  /**
   * 把属性绑定到分类：POST /admin/categories/{categoryId}/attributes
   * 请求体 `{ attributeId, required, sku, sortOrder }`，成功 **201**。
   */
  bindToCategory: (categoryId: string) =>
    `/admin/categories/${encodeURIComponent(categoryId)}/attributes`,
} as const

/** `GET /admin/products` 的查询参数（后端逐项可选，缺省由后端兜底） */
export interface AdminProductListQuery {
  /** 关键词，≤200 字符 */
  q?: string
  /** 分类 ID（十进制字符串） */
  categoryId?: string
  /** 状态：`DRAFT` / `PENDING_REVIEW` / `ON_SALE` / `OFF_SALE` */
  status?: string
  /** 页码，从 1 开始，最大 10000，缺省 1 */
  page?: number
  /** 每页条数，1..100，缺省 20 */
  size?: number
}

/**
 * 管理端 —— 商品目录。
 *
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 已开放的能力（对照后端控制器实测，2026-09-27）：
 * - `GET /admin/products`       分页列表（q / categoryId / status / page / size）
 * - `GET /admin/products/{id}`  商品详情（含媒体、SKU、规格轴）
 *
 * ⚠️ **没有**商品的增 / 改 / 删 / 上下架接口，故商品页面为「列表 + 详情」只读。
 */
export const ADMIN_PRODUCT_ENDPOINTS = {
  /**
   * 分页列表：GET /admin/products?q=&categoryId=&status=&page=&size=
   * → `AdminProductPageResponse { items, total, page, size }`
   *
   * 只在有值时才拼对应参数，避免把 `undefined` 拼成字符串。
   */
  list: (query: AdminProductListQuery = {}) => {
    const params = new URLSearchParams()
    if (query.q) params.set('q', query.q)
    if (query.categoryId) params.set('categoryId', query.categoryId)
    if (query.status) params.set('status', query.status)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/products?${qs}` : '/admin/products'
  },
  /** 详情：GET /admin/products/{productId} → AdminProductDetailResponse */
  detail: (productId: string) => `/admin/products/${encodeURIComponent(productId)}`,
} as const

/**
 * 管理端 —— 媒体文件内容。
 *
 * ⚠️ `GET /admin/files/{fileId}/content` 需 `catalog:manage` 权限，
 * **必须携带 `Authorization` 头**，因此不能直接用于 `<img src>`；
 * 需以 `responseType: 'blob'` 取回后转 object URL（见 `components/AuthedImage`）。
 */
export const ADMIN_FILE_ENDPOINTS = {
  /** 媒体内容：GET /admin/files/{fileId}/content → 二进制 */
  content: (fileId: string) => `/admin/files/${fileId}/content`,
} as const

/** 管理端 —— 用户角色 */
export const ADMIN_USER_ENDPOINTS = {
  /** 覆盖用户角色：PUT /admin/users/{userId}/roles，请求体 `{ roleCodes: string[] }` */
  replaceRoles: (userId: string) => `/admin/users/${encodeURIComponent(userId)}/roles`,
} as const
