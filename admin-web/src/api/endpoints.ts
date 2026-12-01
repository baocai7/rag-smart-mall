/**
 * 管理端大多数接口的路径与查询参数集中定义。
 *
 * 约定：
 * - `apiClient` 的 baseURL 来自 `VITE_API_BASE_URL`（默认 `/api/v1`），
 *   因此本文件里的路径**不含 `/api/v1` 前缀**。
 * - 本文件只构造 URL，不请求接口、不验证权限，也不证明服务端已开放对应能力。
 * - 平台参数路径另在 admin-platform-settings.ts 的定义中维护；知识操作核实路径在业务模块追加 /result。
 * - 多数路径参数用 encodeURIComponent，查询串用 URLSearchParams；页码 != null 时会保留 0，由服务端判定合法性。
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
 * 「单个 SKU」路径：`/admin/products/{productId}/skus/{skuId}`。
 * 被 `ADMIN_PRODUCT_ENDPOINTS` 的 `sku`（PUT）与 `removeSku`（DELETE）共用。
 */
const adminSkuPath = (productId: string, skuId: string): string =>
  `/admin/products/${encodeURIComponent(productId)}/skus/${encodeURIComponent(skuId)}`

/**
 * 「单个媒体关联」路径：`/admin/products/{productId}/media/{fileId}`。
 * 被 `ADMIN_PRODUCT_ENDPOINTS` 的 `media`（PUT）与 `removeMedia`（DELETE）共用。
 */
const adminMediaPath = (productId: string, fileId: string): string =>
  `/admin/products/${encodeURIComponent(productId)}/media/${encodeURIComponent(fileId)}`

/**
 * 管理端 —— 商品目录。
 *
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 已开放的能力（对照后端控制器实测，2026-09-28）：
 * - `GET    /admin/products`                分页列表（q / categoryId / status / page / size）
 * - `GET    /admin/products/{id}`           商品详情（含媒体、SKU、规格轴）
 * - `POST   /admin/products`                新建商品草稿（**无 status 字段，建出来即 `DRAFT`**）
 * - `PATCH  /admin/products/{id}`           编辑（部分更新，必带乐观锁 `version`）
 * - `PATCH  /admin/products/{id}/status`    状态流转（只有 4 条合法边，见 `admin-product.ts`）
 * - `POST   /admin/products/{id}/skus`      SKU 新增
 * - `PUT    /admin/products/{id}/skus/{skuId}`    SKU 整体替换
 * - `DELETE /admin/products/{id}/skus/{skuId}`    SKU 删除（须先停用；需两个版本号参数）
 * - `POST   /admin/products/{id}/media`     媒体关联新增
 * - `PUT    /admin/products/{id}/media/{fileId}`  媒体关联整体替换
 * - `DELETE /admin/products/{id}/media/{fileId}`  媒体关联删除（只需 productVersion）
 *
 * ⚠️ **仍未开放**：删除商品、索引同步、批量导入。
 * 故列表页的「同步」「批量导入」继续置灰。
 * ⚠️ SKU 与媒体的写接口都**只允许 `DRAFT` / `OFF_SALE` 状态的商品**。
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
  /**
   * 新增草稿：POST /admin/products，请求体 `CreateProductPayload`
   * （`productNo` / `categoryId` / `title` 必填，其余可选；契约内**没有** `status`）。
   * 成功 **201**，`data` 为 `AdminProductDetailResponse`，**`status` 恒为 `DRAFT`**。
   */
  create: '/admin/products',
  /**
   * 编辑：PATCH /admin/products/{productId}，请求体 `UpdateProductPayload`。
   *
   * ⚠️ 契约里业务字段都是 `JsonNode`，用于区分「键不传 = 不修改」与「传 `null` = 清空」，
   * `categoryId` / `brandId` 还必须写成 **JSON 数字**（不是字符串），详见 `admin-product.ts`。
   */
  update: (productId: string) => `/admin/products/${encodeURIComponent(productId)}`,
  /**
   * 状态流转：PATCH /admin/products/{productId}/status
   * 请求体 `ChangeProductStatusPayload { status, version }` → `ProductStatusChangeResponse`。
   */
  changeStatus: (productId: string) =>
    `/admin/products/${encodeURIComponent(productId)}/status`,

  /**
   * 新增 SKU：POST /admin/products/{productId}/skus
   * 请求体 `CreateProductSkuPayload`，成功 **201**，`data` 为**整个商品详情**。
   *
   * ⚠️ SKU 的写操作只允许 `DRAFT` / `OFF_SALE` 状态的商品（后端 `ProductSkuWriteService`）。
   */
  createSku: (productId: string) =>
    `/admin/products/${encodeURIComponent(productId)}/skus`,
  /** 整体替换 SKU：PUT /admin/products/{productId}/skus/{skuId}，请求体 `ReplaceProductSkuPayload` */
  sku: adminSkuPath,
  /**
   * 删除 SKU：DELETE /admin/products/{productId}/skus/{skuId}?version=&productVersion=
   *
   * 两个版本号都是**必填**查询参数（后端缺任一个即 `ERR-001`）；
   * 成功返回 **204 无响应体**。后端要求该 SKU 已停用（`status = DISABLED`）。
   */
  removeSku: (productId: string, skuId: string, version: number, productVersion: number) =>
    `${adminSkuPath(productId, skuId)}?version=${version}&productVersion=${productVersion}`,

  /**
   * 新增媒体关联：POST /admin/products/{productId}/media
   * 请求体 `CreateProductMediaPayload`（`fileId` 必须是**已上传且 ACTIVE** 的文件），
   * 成功 **201**，`data` 为整个商品详情。
   */
  createMedia: (productId: string) =>
    `/admin/products/${encodeURIComponent(productId)}/media`,
  /** 整体替换媒体：PUT /admin/products/{productId}/media/{fileId}，请求体 `ReplaceProductMediaPayload` */
  media: adminMediaPath,
  /**
   * 删除媒体关联：DELETE /admin/products/{productId}/media/{fileId}?productVersion=N
   *
   * ⚠️ 这里**只传 `productVersion`**（与 SKU 的删除不同，媒体项自身没有乐观锁版本）；
   * 成功返回 **204 无响应体**。只删关联，不删 MinIO 里的文件对象。
   */
  removeMedia: (productId: string, fileId: string, productVersion: number) =>
    `${adminMediaPath(productId, fileId)}?productVersion=${productVersion}`,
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
  /**
   * 上传商品媒体：POST /admin/files/product-media（**multipart/form-data**，字段名 `file`）。
   *
   * 后端限制（`ProductMediaUploadService` 实测）：
   * - 仅接受 `png` / `jpg` / `jpeg` / `webp` / `mp4` / `pdf`（按**扩展名**判定，
   *   且必须与声明的 MIME 一致，还会校验**文件头魔数**）；
   * - 单文件 ≤ **10 MiB**；
   * - 成功 **201**，返回 `ProductMediaUploadResponse { fileId, originalName, contentType,
   *   sizeBytes, sha256, status }`，此时 `status` 为 `ACTIVE`。
   *
   * ⚠️ 上传得到的 `status` 必须是 `ACTIVE`，才能被 `POST /admin/products/{id}/media` 关联。
   */
  upload: '/admin/files/product-media',
} as const

/** 管理端 —— 用户角色 */
export const ADMIN_USER_ENDPOINTS = {
  /** 覆盖用户角色：PUT /admin/users/{userId}/roles，请求体 `{ roleCodes: string[] }` */
  replaceRoles: (userId: string) => `/admin/users/${encodeURIComponent(userId)}/roles`,
} as const

/** `GET /admin/fulfillment/orders` 查询参数（Day29A / §5.40） */
export interface AdminFulfillmentQueueQuery {
  warehouseId?: string
  /** `ALL` | `PAID` | `PICKING`，缺省后端按 ALL */
  status?: string
  paidFrom?: string
  paidTo?: string
  /** 页码从 1 开始 */
  page?: number
  size?: number
}

/**
 * 管理端 —— 订单履约（B09/B10）。
 *
 * 需同时具备 `fulfillment:manage` 与 `order:read-authorized`；
 * mock-events 额外要求 `PLATFORM_ADMIN`。
 *
 * 已开放：队列、领取、发货、追加物流事件 / mock-events。
 * ⚠️ 无「已领取发货单列表」接口；发货页靠领取后跳转携带的 shipmentId + version。
 */
export const ADMIN_FULFILLMENT_ENDPOINTS = {
  listOrders: (query: AdminFulfillmentQueueQuery = {}) => {
    const params = new URLSearchParams()
    if (query.warehouseId) params.set('warehouseId', query.warehouseId)
    if (query.status) params.set('status', query.status)
    if (query.paidFrom) params.set('paidFrom', query.paidFrom)
    if (query.paidTo) params.set('paidTo', query.paidTo)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/fulfillment/orders?${qs}` : '/admin/fulfillment/orders'
  },
  claim: (orderId: string, warehouseId: string) =>
    `/admin/fulfillment/orders/${encodeURIComponent(orderId)}/warehouses/${encodeURIComponent(warehouseId)}/claim`,
  ship: (shipmentId: string) =>
    `/admin/fulfillment/shipments/${encodeURIComponent(shipmentId)}/ship`,
  appendEvent: (shipmentId: string) =>
    `/admin/fulfillment/shipments/${encodeURIComponent(shipmentId)}/events`,
  appendMockEvent: (shipmentId: string) =>
    `/admin/fulfillment/shipments/${encodeURIComponent(shipmentId)}/mock-events`,
} as const

/** `GET /admin/inventory` 查询参数（Day28A / §5.38） */
export interface AdminInventoryListQuery {
  warehouseId?: string
  skuId?: string
  q?: string
  page?: number
  size?: number
}

/**
 * 管理端 —— 库存盘点（B11 / Day28）。
 * 需 `inventory:manage`；仓库列表 + 库存余额 + 流水 + 现存量调整（Idempotency-Key）。
 */
export const ADMIN_INVENTORY_ENDPOINTS = {
  warehouses: '/admin/warehouses',
  list: (query: AdminInventoryListQuery = {}) => {
    const params = new URLSearchParams()
    if (query.warehouseId) params.set('warehouseId', query.warehouseId)
    if (query.skuId) params.set('skuId', query.skuId)
    if (query.q) params.set('q', query.q)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/inventory?${qs}` : '/admin/inventory'
  },
  logs: (inventoryId: string, page = 1, size = 20) =>
    `/admin/inventory/${encodeURIComponent(inventoryId)}/logs?page=${page}&size=${size}`,
  adjust: (inventoryId: string) =>
    `/admin/inventory/${encodeURIComponent(inventoryId)}/adjustments`,
} as const

/** `GET /admin/catalog/index-jobs`（B05 商品索引任务） */
export interface AdminProductIndexJobQuery {
  productId?: string
  jobType?: string
  status?: string
  stage?: string
  page?: number
  size?: number
}

/**
 * 管理端 —— 商品索引任务（B05）。
 * 需 `index-job:manage`（PRODUCT_OPERATOR / PLATFORM_ADMIN）。
 * 重试仅登记 RETRY_WAIT，不宣称 Outbox worker / ES alias 已执行。
 */
export const ADMIN_PRODUCT_INDEX_ENDPOINTS = {
  jobs: (query: AdminProductIndexJobQuery = {}) => {
    const params = new URLSearchParams()
    if (query.productId) params.set('productId', query.productId)
    if (query.jobType) params.set('jobType', query.jobType)
    if (query.status) params.set('status', query.status)
    if (query.stage) params.set('stage', query.stage)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/catalog/index-jobs?${qs}` : '/admin/catalog/index-jobs'
  },
  jobDetail: (jobId: string) =>
    `/admin/catalog/index-jobs/${encodeURIComponent(jobId)}`,
  retryJob: (jobId: string) =>
    `/admin/catalog/index-jobs/${encodeURIComponent(jobId)}/retry`,
} as const

/** `GET /admin/knowledge/sources`（Day36A） */
export interface AdminKnowledgeSourceQuery {
  productId?: string
  status?: string
  page?: number
  size?: number
}

/** `GET /admin/knowledge/versions`（Day36B） */
export interface AdminKnowledgeVersionQuery {
  sourceId: string
  status?: string
  page?: number
  size?: number
}

/** `GET /admin/knowledge/versions/{versionId}/chunks/preview`（Day39B） */
export interface AdminKnowledgeChunkPreviewQuery {
  page?: number
  size?: number
}

/** `GET /admin/knowledge/jobs`（列表 / 详情 / 重试） */
export interface AdminKnowledgeJobQuery {
  versionId?: string
  status?: string
  stage?: string
  page?: number
  size?: number
}

/**
 * 管理端 —— 知识库（B05/B06/B07 子集）。
 * 需 `knowledge:manage`。Day36B–F 已开放创建/详情/元数据/商品绑定/启停；
 * 这里也定义版本发布/回滚/停用路径；发出请求或收到受理回执不代表异步索引已经完成。
 */
export const ADMIN_KNOWLEDGE_ENDPOINTS = {
  sources: (query: AdminKnowledgeSourceQuery = {}) => {
    const params = new URLSearchParams()
    if (query.productId) params.set('productId', query.productId)
    if (query.status) params.set('status', query.status)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/knowledge/sources?${qs}` : '/admin/knowledge/sources'
  },
  /** GET /admin/knowledge/sources/{sourceId} */
  sourceDetail: (sourceId: string) =>
    `/admin/knowledge/sources/${encodeURIComponent(sourceId)}`,
  /** POST /admin/knowledge/sources → 201 */
  createSource: '/admin/knowledge/sources',
  /** PATCH /admin/knowledge/sources/{sourceId}（仅无知识版本时可改） */
  updateSource: (sourceId: string) =>
    `/admin/knowledge/sources/${encodeURIComponent(sourceId)}`,
  /** PUT /admin/knowledge/sources/{sourceId}/product（仅无知识版本时可改绑） */
  updateSourceProduct: (sourceId: string) =>
    `/admin/knowledge/sources/${encodeURIComponent(sourceId)}/product`,
  /** PATCH /admin/knowledge/sources/{sourceId}/status */
  updateSourceStatus: (sourceId: string) =>
    `/admin/knowledge/sources/${encodeURIComponent(sourceId)}/status`,
  versions: (query: AdminKnowledgeVersionQuery) => {
    const params = new URLSearchParams()
    params.set('sourceId', query.sourceId)
    if (query.status) params.set('status', query.status)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    return `/admin/knowledge/versions?${params.toString()}`
  },
  uploadVersion: (sourceId: string) =>
    `/admin/knowledge/sources/${encodeURIComponent(sourceId)}/versions`,
  /** GET /admin/knowledge/versions/{versionId}/chunks/preview — 只读，不落库 */
  chunkPreview: (versionId: string, query: AdminKnowledgeChunkPreviewQuery = {}) => {
    const params = new URLSearchParams()
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    const base = `/admin/knowledge/versions/${encodeURIComponent(versionId)}/chunks/preview`
    return qs ? `${base}?${qs}` : base
  },
  jobs: (query: AdminKnowledgeJobQuery = {}) => {
    const params = new URLSearchParams()
    if (query.versionId) params.set('versionId', query.versionId)
    if (query.status) params.set('status', query.status)
    if (query.stage) params.set('stage', query.stage)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/knowledge/jobs?${qs}` : '/admin/knowledge/jobs'
  },
  jobDetail: (jobId: string) => `/admin/knowledge/jobs/${encodeURIComponent(jobId)}`,
  retryJob: (jobId: string) => `/admin/knowledge/jobs/${encodeURIComponent(jobId)}/retry`,
  /** POST /admin/knowledge/versions/{versionId}/publish */
  publishVersion: (versionId: string) =>
    `/admin/knowledge/versions/${encodeURIComponent(versionId)}/publish`,
  /** POST /admin/knowledge/versions/{versionId}/rollback */
  rollbackVersion: (versionId: string) =>
    `/admin/knowledge/versions/${encodeURIComponent(versionId)}/rollback`,
  /** POST /admin/knowledge/versions/{versionId}/disable */
  disableVersion: (versionId: string) =>
    `/admin/knowledge/versions/${encodeURIComponent(versionId)}/disable`,
} as const

/** `GET /admin/cs/faqs` 查询参数（B16 FAQ 管理） */
export interface AdminFaqQuery {
  productId?: string
  status?: string
  page?: number
  size?: number
}

/**
 * 管理端 —— 客服与质量 FAQ 管理（B16）。
 * 需 `faq:manage`。支持 FAQ 创建、版本草稿、提交审核、审核发布联动 RAG。
 */
export const ADMIN_FAQ_ENDPOINTS = {
  list: (query: AdminFaqQuery = {}) => {
    const params = new URLSearchParams()
    if (query.productId) params.set('productId', query.productId)
    if (query.status) params.set('status', query.status)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/cs/faqs?${qs}` : '/admin/cs/faqs'
  },
  create: '/admin/cs/faqs',
  detail: (faqId: string) => `/admin/cs/faqs/${encodeURIComponent(faqId)}`,
  createVersion: (faqId: string) =>
    `/admin/cs/faqs/${encodeURIComponent(faqId)}/versions`,
  updateDraft: (faqId: string, versionId: string) =>
    `/admin/cs/faqs/${encodeURIComponent(faqId)}/versions/${encodeURIComponent(versionId)}`,
  submitVersion: (faqId: string, versionId: string) =>
    `/admin/cs/faqs/${encodeURIComponent(faqId)}/versions/${encodeURIComponent(versionId)}/submit`,
  approveVersion: (faqId: string, versionId: string) =>
    `/admin/cs/faqs/${encodeURIComponent(faqId)}/versions/${encodeURIComponent(versionId)}/approve`,
} as const

/** `GET /admin/platform/alerts` 查询参数（B24 告警监控） */
export interface AdminAlertQuery {
  status?: string
  severity?: string
  component?: string
  limit?: number
}

/** 管理端 —— 平台健康与告警（B24） */
export const ADMIN_HEALTH_ENDPOINTS = {
  health: '/admin/platform/health',
  alerts: (query: AdminAlertQuery = {}) => {
    const params = new URLSearchParams()
    if (query.status) params.set('status', query.status)
    if (query.severity) params.set('severity', query.severity)
    if (query.component) params.set('component', query.component)
    if (query.limit != null) params.set('limit', String(query.limit))
    const qs = params.toString()
    return qs ? `/admin/platform/alerts?${qs}` : '/admin/platform/alerts'
  },
  acknowledgeAlert: (alertId: string) =>
    `/admin/platform/alerts/${encodeURIComponent(alertId)}/acknowledgement`,
  closeAlert: (alertId: string) =>
    `/admin/platform/alerts/${encodeURIComponent(alertId)}/closure`,
} as const

/** `GET /admin/platform/audit-logs` 查询参数（B25 平台审计） */
export interface AdminAuditQuery {
  actorUserId?: string
  actionCode?: string
  targetType?: string
  targetId?: string
  resultCode?: string
  traceId?: string
  from?: string
  to?: string
  cursor?: string
  limit?: number
}

/** 管理端 —— 平台审计日志与高风险导出（B25） */
export const ADMIN_AUDIT_ENDPOINTS = {
  list: (query: AdminAuditQuery = {}) => {
    const params = new URLSearchParams()
    if (query.actorUserId) params.set('actorUserId', query.actorUserId)
    if (query.actionCode) params.set('actionCode', query.actionCode)
    if (query.targetType) params.set('targetType', query.targetType)
    if (query.targetId) params.set('targetId', query.targetId)
    if (query.resultCode) params.set('resultCode', query.resultCode)
    if (query.traceId) params.set('traceId', query.traceId)
    if (query.from) params.set('from', query.from)
    if (query.to) params.set('to', query.to)
    if (query.cursor) params.set('cursor', query.cursor)
    if (query.limit != null) params.set('limit', String(query.limit))
    const qs = params.toString()
    return qs ? `/admin/platform/audit-logs?${qs}` : '/admin/platform/audit-logs'
  },
  exportRequests: (query: AdminAuditQuery = {}) => {
    const params = new URLSearchParams()
    if (query.actorUserId) params.set('actorUserId', query.actorUserId)
    if (query.actionCode) params.set('actionCode', query.actionCode)
    if (query.targetType) params.set('targetType', query.targetType)
    if (query.targetId) params.set('targetId', query.targetId)
    if (query.resultCode) params.set('resultCode', query.resultCode)
    if (query.traceId) params.set('traceId', query.traceId)
    if (query.from) params.set('from', query.from)
    if (query.to) params.set('to', query.to)
    const qs = params.toString()
    return qs ? `/admin/platform/audit-logs/export-requests?${qs}` : '/admin/platform/audit-logs/export-requests'
  },
  exportRequestDetail: (requestId: string) =>
    `/admin/platform/audit-logs/export-requests/${encodeURIComponent(requestId)}`,
  decideExport: (requestId: string) =>
    `/admin/platform/audit-logs/export-requests/${encodeURIComponent(requestId)}/decision`,
  downloadExport: (requestId: string) =>
    `/admin/platform/audit-logs/export-requests/${encodeURIComponent(requestId)}/download`,
} as const

/** 管理端 —— MCP 工具策略与注册表（B23） */
export const ADMIN_MCP_ENDPOINTS = {
  tools: (roleCode?: string) =>
    roleCode ? `/admin/mcp/tools?roleCode=${encodeURIComponent(roleCode)}` : '/admin/mcp/tools',
} as const

/** `GET /admin/catalog/search-analytics` 查询参数（B05/B26 搜索分析） */
export interface AdminSearchAnalyticsQuery {
  from?: string
  to?: string
  queryFingerprint?: string
  outcome?: string
  mode?: string
  page?: number
  size?: number
}

/** 管理端 —— 搜索分析与按日趋势（B05/B26） */
export const ADMIN_SEARCH_ANALYTICS_ENDPOINTS = {
  list: (query: AdminSearchAnalyticsQuery = {}) => {
    const params = new URLSearchParams()
    if (query.from) params.set('from', query.from)
    if (query.to) params.set('to', query.to)
    if (query.queryFingerprint) params.set('queryFingerprint', query.queryFingerprint)
    if (query.outcome) params.set('outcome', query.outcome)
    if (query.mode) params.set('mode', query.mode)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/catalog/search-analytics?${qs}` : '/admin/catalog/search-analytics'
  },
  trends: (from: string, to: string) => {
    const params = new URLSearchParams()
    params.set('from', from)
    params.set('to', to)
    return `/admin/catalog/search-analytics/trends?${params.toString()}`
  },
} as const

/** 管理端 —— 模型调用配额与预算（B20/B24） */
export const ADMIN_MODEL_BUDGET_ENDPOINTS = {
  snapshot: '/admin/platform/model-budget',
} as const

/** `GET /admin/ai/models` 查询参数（B20 模型档案） */
export interface AdminModelQuery {
  capability?: string
  status?: string
}

/** `GET /admin/ai/prompt-templates` 查询参数（B22 Prompt 模板） */
export interface AdminPromptTemplateQuery {
  status?: string
}

/** `GET /admin/ai/prompt-templates/{code}/versions` 查询参数 */
export interface AdminPromptVersionQuery {
  status?: string
}

/** 管理端 —— 模型档案与 Prompt 模板管理（B20/B22） */
export const ADMIN_AI_ENDPOINTS = {
  models: (query: AdminModelQuery = {}) => {
    const params = new URLSearchParams()
    if (query.capability) params.set('capability', query.capability)
    if (query.status) params.set('status', query.status)
    const qs = params.toString()
    return qs ? `/admin/ai/models?${qs}` : '/admin/ai/models'
  },
  templates: (query: AdminPromptTemplateQuery = {}) => {
    const params = new URLSearchParams()
    if (query.status) params.set('status', query.status)
    const qs = params.toString()
    return qs ? `/admin/ai/prompt-templates?${qs}` : '/admin/ai/prompt-templates'
  },
  versions: (templateCode: string, query: AdminPromptVersionQuery = {}) => {
    const params = new URLSearchParams()
    if (query.status) params.set('status', query.status)
    const qs = params.toString()
    const base = `/admin/ai/prompt-templates/${encodeURIComponent(templateCode)}/versions`
    return qs ? `${base}?${qs}` : base
  },
  createDraft: (templateCode: string) =>
    `/admin/ai/prompt-templates/${encodeURIComponent(templateCode)}/versions`,
  activateVersion: (versionId: string) =>
    `/admin/ai/prompt-versions/${encodeURIComponent(versionId)}/activation`,
} as const

/** `GET /admin/cs/tickets` 查询参数（B14 咨询队列） */
export interface AdminCsQuery {
  priority?: string
  status?: string
  triggerReason?: string
  q?: string
  page?: number
  size?: number
}

/** 管理端 —— 客服咨询队列与接管（B14/B15） */
export const ADMIN_CS_ENDPOINTS = {
  // 只将 status/page/size 发给服务端；priority、triggerReason、q 在 admin-cs.ts 的当前页结果上再过滤。
  inbox: (query: AdminCsQuery = {}) => {
    const params = new URLSearchParams()
    if (query.status) params.set('status', query.status)
    if (query.page != null) params.set('page', String(query.page))
    if (query.size != null) params.set('size', String(query.size))
    const qs = params.toString()
    return qs ? `/admin/cs/conversations?${qs}` : '/admin/cs/conversations'
  },
  detail: (ticketId: string) => `/admin/cs/tickets/${encodeURIComponent(ticketId)}`,
  takeover: (ticketId: string) => `/admin/cs/tickets/${encodeURIComponent(ticketId)}/takeover`,
  reply: (ticketId: string) => `/admin/cs/tickets/${encodeURIComponent(ticketId)}/reply`,
  release: (ticketId: string) => `/admin/cs/tickets/${encodeURIComponent(ticketId)}/release`,
  stats: '/admin/cs/stats',
} as const

/** 管理端 —— RAG 质量与黄金评测集（B18/B19） */
export const ADMIN_EVALUATION_ENDPOINTS = {
  datasets: '/admin/ai/evaluations/datasets',
  datasetCases: (datasetId: string) =>
    `/admin/ai/evaluations/datasets/${encodeURIComponent(datasetId)}/cases`,
  runEval: (datasetId: string) =>
    `/admin/ai/evaluations/datasets/${encodeURIComponent(datasetId)}/run`,
  qualityMetrics: (timeRange = 'today') =>
    `/admin/ai/quality/metrics?timeRange=${encodeURIComponent(timeRange)}`,
  degradationEvents: '/admin/ai/quality/degradation-events',
} as const

/** 管理端 —— 履约异常与退货入库（B12/B13） */
export const ADMIN_FULFILLMENT_EXCEPTION_ENDPOINTS = {
  exceptions: '/admin/fulfillment/exceptions',
  updateExceptionStatus: (id: string) =>
    `/admin/fulfillment/exceptions/${encodeURIComponent(id)}/status`,
  returns: '/admin/fulfillment/returns',
  inspectReturn: (afterSaleNo: string) =>
    `/admin/fulfillment/returns/${encodeURIComponent(afterSaleNo)}/inspection`,
} as const

/** 管理端 —— 智能客服点踩与反馈标注（B17） */
export const ADMIN_FEEDBACK_ENDPOINTS = {
  feedbacks: (status?: string) =>
    status ? `/admin/cs/feedbacks?status=${encodeURIComponent(status)}` : '/admin/cs/feedbacks',
  annotate: (id: string) => `/admin/cs/feedbacks/${encodeURIComponent(id)}/annotate`,
  reset: (id: string) => `/admin/cs/feedbacks/${encodeURIComponent(id)}/reset`,
  stats: '/admin/cs/feedbacks/stats',
} as const

/** 管理端 —— 运营工作台（B01，Day56 / Day65 角色待办计数、健康摘要、快捷入口与待办明细） */
export const ADMIN_DASHBOARD_ENDPOINTS = {
  /** 默认计数：GET /admin/dashboard（严格无参数） */
  counts: '/admin/dashboard',
  /** 健康摘要：GET /admin/dashboard?view=health */
  health: '/admin/dashboard?view=health',
  /** 快捷入口：GET /admin/dashboard?view=shortcuts */
  shortcuts: '/admin/dashboard?view=shortcuts',
  /** 待办明细：GET /admin/dashboard?view=tasks&metric={metric}&page={page}&size={size} */
  tasks: (metric: string, page = 1, size = 10) =>
    `/admin/dashboard?view=tasks&metric=${encodeURIComponent(metric)}&page=${page}&size=${size}`,
} as const





