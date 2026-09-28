import apiClient from './apiClient'
import { ADMIN_PRODUCT_ENDPOINTS } from './endpoints'
import type { AdminProductListQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 商品目录接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 后端 `AdminProductController` 当前开放五个方法：
 * - `GET   /admin/products`              分页列表（q / categoryId / status / page / size）
 * - `GET   /admin/products/{id}`         商品详情（含媒体、SKU、规格轴）
 * - `POST  /admin/products`              新建草稿（无 `status`，建出来即 `DRAFT`）
 * - `PATCH /admin/products/{id}`         编辑（部分更新，必带乐观锁版本）
 * - `PATCH /admin/products/{id}/status`  状态流转（4 条合法边）
 *
 * ⚠️ **没有**删除商品 / 索引同步 / 批量导入接口，也没有 SKU、媒体的写接口，
 * 页面侧对应入口继续置灰，SKU 与媒体仍为只读展示。
 */

/**
 * 商品状态 —— 后端 `status` 的全部合法取值（建表 SQL 的 CHECK 约束）。
 *
 * 筛选下拉、列表 / 详情的状态标签都以此为准，保证口径唯一。
 */
export const PRODUCT_STATUS_LABELS: Readonly<Record<string, string>> = {
  DRAFT: '草稿',
  PENDING_REVIEW: '待审核',
  ON_SALE: '在售',
  OFF_SALE: '已下架',
}

/**
 * 状态下拉选项（顺序与后端枚举一致）。
 *
 * 每一项形如 `{ value: 'ON_SALE', label: '在售' }`，可直接供 `el-option` 使用；
 * 「全部状态」由调用方用空值表达，不放进本数组（后端缺省即不按状态过滤）。
 */
export const PRODUCT_STATUSES: ReadonlyArray<{ value: string; label: string }> = Object.entries(
  PRODUCT_STATUS_LABELS,
).map(([value, label]) => ({ value, label }))

/**
 * 状态流转表 —— **逐条照抄后端 `ProductStatusService.ALLOWED_TRANSITIONS`**。
 *
 * ```java
 * DRAFT → PENDING_REVIEW
 * PENDING_REVIEW → ON_SALE
 * ON_SALE → OFF_SALE
 * OFF_SALE → PENDING_REVIEW
 * ```
 *
 * 只有这 4 条边，其它组合后端一律返回 `ERR-007`。
 * 前端**不另造状态机**，本表只用于「渲染当前允许的下一步」，不承担校验职责
 * （合法性最终由后端判定，前端按失败处理）。
 */
export const PRODUCT_STATUS_TRANSITIONS: Readonly<Record<string, readonly string[]>> = {
  DRAFT: ['PENDING_REVIEW'],
  PENDING_REVIEW: ['ON_SALE'],
  ON_SALE: ['OFF_SALE'],
  OFF_SALE: ['PENDING_REVIEW'],
}

/**
 * 「当前状态 → 该状态下可执行的动作名」，供页面直接当按钮文案用。
 *
 * 注意 key 是**当前状态**（因为 `OFF_SALE → PENDING_REVIEW` 与 `DRAFT → PENDING_REVIEW`
 * 目标相同但动作名不同：前者是「重新提交审核」）。
 * 与 `PRODUCT_STATUS_TRANSITIONS` 一一对应，同样是照抄后端这 4 条边。
 */
export const PRODUCT_STATUS_ACTION_LABELS: Readonly<Record<string, string>> = {
  DRAFT: '提交审核',
  PENDING_REVIEW: '发布上架',
  ON_SALE: '下架',
  OFF_SALE: '重新提交审核',
}

/** 状态码 → 中文；未知值**原样回显**，便于联调排查 */
export function productStatusLabel(status: string): string {
  return PRODUCT_STATUS_LABELS[status] ?? status
}

/** 列表页的一行（`AdminProductPageResponse.items` 的元素） */
export interface AdminProductItem {
  id: string
  /** SPU 编码，如 SPU-1001 */
  productNo: string
  title: string
  brand: string
  /**
   * 封面**路径**（不是绝对 URL），形如 `/api/v1/admin/files/{fileId}/content`。
   *
   * ⚠️ 该接口需 `catalog:manage` 权限并携带 `Authorization` 头，
   * 不能直接塞进 `<img src>`，必须交 `AuthedImage` 以 blob 方式取回。无封面时为 `''`。
   */
  cover: string
  categoryId: string
  categoryName: string
  /** SKU 数量（列表接口**不返回**库存字段） */
  skuCount: number
  /** `DRAFT` / `PENDING_REVIEW` / `ON_SALE` / `OFF_SALE` */
  status: string
  mysqlVersion: number
  esVersion: number
  /** `LocalDateTime.toString()`，如 `2026-09-27T15:04:05` */
  updatedAt: string
  /**
   * 价格 —— `BigDecimal.toPlainString()` 的**字符串**（如 `"899.00"`）。
   *
   * ⚠️ 列表只给**单一**价格（非区间），页面按单值展示。
   */
  price: string
}

/** 分页列表响应（`GET /admin/products` 的 `data`） */
export interface AdminProductPageResponse {
  items: AdminProductItem[]
  total: number
  page: number
  size: number
}

/** 详情页的媒体项（`media[]` 元素） */
export interface AdminProductMedia {
  fileId: string
  /** 同列表 `cover`，是需鉴权的路径；`AuthedImage` 优先接 `fileId` */
  url: string
  /** `IMAGE` 等；`images` 即由 `type === 'IMAGE'` 的项派生 */
  type: string
  /** 是否主图 */
  main: boolean
  sort: number
  altText: string
}

/** 详情页的 SKU */
export interface AdminProductSku {
  id: string
  code: string
  barcode: string
  /** 规格组合，如 `{ "颜色": "曜石黑", "版本": "标准版" }` */
  specs: Record<string, string>
  /** `BigDecimal.toPlainString()` 字符串 */
  price: string
  /** 市场价；后端为 null 时给 `''` */
  marketPrice: string
  weightGrams: number
  /**
   * 库存**提示值**（非真实库存），仅供页面辅助展示。
   */
  stockHint: number
  onSale: boolean
  version: number
}

/** 详情页的规格轴（如 `{ name: '颜色', values: ['曜石黑', '雾银'] }`） */
export interface AdminProductSpecAxis {
  name: string
  values: string[]
}

/**
 * 商品详情响应（`GET /admin/products/{productId}` 的 `data`）。
 *
 * 404 时后端返回 `ERR-005「Product was not found.」`，页面据此给友好提示。
 */
export interface AdminProductDetailResponse {
  id: string
  productNo: string
  title: string
  subtitle: string
  brandId: string
  brand: string
  categoryId: string
  categoryName: string
  /** 封面路径，同列表 `cover`；无图为 `''` */
  cover: string
  /** 由 `media` 中 `type === 'IMAGE'` 派生的 url 列表 */
  images: string[]
  sellingPoints: string[]
  description: string
  /**
   * ⚠️ 后端目前**恒为空字符串**，页面为空时不渲染该区块（不编造内容）。
   */
  usageSummary: string
  servicePolicy: string
  status: string
  mysqlVersion: number
  esVersion: number
  /** 未发布时为 `''` */
  publishedAt: string
  updatedAt: string
  media: AdminProductMedia[]
  skus: AdminProductSku[]
  specAxes: AdminProductSpecAxis[]
}

/**
 * 新建商品草稿请求体（`POST /admin/products`）。
 *
 * ⚠️ 契约里**没有** `status`：后端 `insert` 把状态硬编码成 `'DRAFT'`，
 * 因此新建出来的商品**一定是草稿**，要上架必须再走状态流转。
 *
 * 另有两处后端会改动输入值，页面已给出提示：
 * - `productNo` 会被 `trim()` 并**转成大写**，且必须匹配 `[A-Z0-9][A-Z0-9_-]{0,31}`；
 * - 文本字段（`title` / `subtitle` / `sellingPoints` 各项）都会被 `trim()`。
 *
 * `categoryId` / `brandId` 在 POST 契约里是 `Long`，Jackson 允许把 JSON 字符串强转为 Long，
 * 故这里用**十进制字符串**：ID 是 19 位雪花值，超出 `Number.MAX_SAFE_INTEGER`，
 * 用 JS number 会丢精度。
 */
export interface CreateProductPayload {
  /** 商品编码：≤32，创建后不可修改（后端 PATCH 不接受该字段） */
  productNo: string
  /** 分类 ID（十进制字符串），必填且必须是已存在的分类 */
  categoryId: string
  /** 品牌 ID（十进制字符串），可选 */
  brandId?: string
  /** 标题：1..200 字符 */
  title: string
  /** 副标题：≤255 字符，可空 */
  subtitle?: string
  /** 卖点：每项 ≤200 字符、不可重复、最多 20 条（后端 `ProductWriteService` 约束） */
  sellingPoints?: string[]
  /** 商品描述：≤200000 字符，**仅纯文本**（含 `<` / `>` 会被拒绝） */
  description?: string
  /** 服务承诺：≤10000 字符，**仅纯文本** */
  servicePolicy?: string
}

/**
 * 编辑商品请求体（`PATCH /admin/products/{productId}`，部分更新）。
 *
 * 语义照后端 `JsonNode` 契约：
 * - **属性不传（`undefined`）= 不修改该字段**；
 * - **显式传 `null` = 清空该字段**（可清空的只有 `brandId` / `subtitle` /
 *   `description` / `servicePolicy`；`sellingPoints` 传 `[]` 清空）。
 *
 * `categoryId` / `title` 传 `null` 等价于「不修改」——后端不允许把它们清空。
 */
export interface UpdateProductPayload {
  /** 分类 ID（十进制字符串）；不传 = 不修改 */
  categoryId?: string
  /**
   * 品牌 ID（十进制字符串）或 `null`（= 清空品牌）。
   *
   * ⚠️ **本字段必填**（允许 `null`，但**不能不传**）：这是绕开后端一个缺陷的硬性要求，
   * 详见 `adminProductApi.updateProduct` 的注释。调用方请始终把商品的当前品牌传进来。
   */
  brandId: string | null
  /** 标题；不传 = 不修改 */
  title?: string
  /** 副标题；不传 = 不修改，传 `null` = 清空 */
  subtitle?: string | null
  /** 卖点；不传 = 不修改，传 `[]` = 清空 */
  sellingPoints?: string[]
  /** 商品描述（仅纯文本）；不传 = 不修改，传 `null` = 清空 */
  description?: string | null
  /** 服务承诺（仅纯文本）；不传 = 不修改，传 `null` = 清空 */
  servicePolicy?: string | null
  /** 乐观锁版本：**必填**，取该商品当前的 `mysqlVersion` */
  version: number
}

/** 状态流转请求体（`PATCH /admin/products/{productId}/status`） */
export interface ChangeProductStatusPayload {
  /** 目标状态；只接受 `PRODUCT_STATUS_TRANSITIONS` 给出的下一步，其余后端返回 `ERR-007` */
  status: string
  /** 乐观锁版本：取该商品当前的 `mysqlVersion` */
  version: number
}

/**
 * 状态流转响应（`PATCH …/status` 的 `data`）。
 *
 * `product` 是流转后的最新详情（`mysqlVersion` 已 +1），页面可直接据它刷新本地状态；
 * `outboxEventId` 是后端 outbox 事件 ID，仅用于排查，不参与展示。
 */
export interface ProductStatusChangeResponse {
  product: AdminProductDetailResponse
  outboxEventId: string
}

/** 十进制非负整数字符串：ID 原样拼进 JSON 文本前用它兜底，杜绝精度损失与内容注入 */
const DECIMAL_ID_PATTERN = /^[0-9]+$/

/**
 * 把 `UpdateProductPayload` 序列化为 **JSON 文本**（而不是普通对象）。
 *
 * 为什么需要这么绕：
 * 1. 后端 `UpdateProductRequest` 的 `categoryId` / `brandId` 是 `JsonNode`，且
 *    `AdminProductController.nullablePositiveLong` 要求 `node.isIntegralNumber()`
 *    —— 传 JSON **字符串**会被判 `ERR-001「categoryId must be a positive integer or null.」`；
 * 2. 传 JS number 又会丢精度：ID 是 19 位雪花值（如 `2103442629232693249`），
 *    超过 `Number.MAX_SAFE_INTEGER`，`JSON.stringify` 会写成 `2103442629232693200`，
 *    后端随即回 `ERR-005「Category was not found.」`（均已实测复现）。
 *
 * 所以只有「把 ID 作为**裸数字字面量**写进 JSON 文本」这一条路。
 * `apiClient.patch` 的 `data` 传字符串时 axios 会原样发出（不再自行 `JSON.stringify`），
 * 请求头仍是 `application/json`。
 *
 * 只有值为 `undefined` 时才省略该键（= 不修改）；显式 `null` 原样写出（= 清空）。
 */
function serializeUpdatePayload(payload: UpdateProductPayload): string {
  const fields: string[] = []
  const put = (key: string, raw: string): void => {
    fields.push(`"${key}":${raw}`)
  }
  const putText = (key: string, value: string | null): void => {
    put(key, value === null ? 'null' : JSON.stringify(value))
  }
  const putId = (key: string, value: string | null): void => {
    if (value === null) {
      put(key, 'null')
      return
    }
    if (!DECIMAL_ID_PATTERN.test(value)) {
      throw new Error(`非法的 ID「${value}」：ID 必须是十进制整数字符串`)
    }
    put(key, value)
  }

  if (payload.categoryId !== undefined) putId('categoryId', payload.categoryId)
  // brandId 必填：无论是否变化都要写出，用于绕开后端 brand_id 读成 0 的缺陷（见 updateProduct 注释）
  putId('brandId', payload.brandId)
  if (payload.title !== undefined) putText('title', payload.title)
  if (payload.subtitle !== undefined) putText('subtitle', payload.subtitle)
  if (payload.sellingPoints !== undefined) {
    put('sellingPoints', JSON.stringify(payload.sellingPoints))
  }
  if (payload.description !== undefined) putText('description', payload.description)
  if (payload.servicePolicy !== undefined) putText('servicePolicy', payload.servicePolicy)
  put('version', String(payload.version))

  return `{${fields.join(',')}}`
}

export const adminProductApi = {
  /**
   * 商品分页列表：GET /admin/products
   *
   * 查询参数逐项可选，非法值由后端统一返回 `ERR-001`，
   * 因此**不在前端做重复校验**（如 page 上限、size 范围都交给后端兜底）。
   */
  async listProducts(query: AdminProductListQuery = {}): Promise<AdminProductPageResponse> {
    const raw = await apiClient.get<unknown>(ADMIN_PRODUCT_ENDPOINTS.list(query))
    const data = unwrapEnvelope<AdminProductPageResponse | null>(raw)
    // `data` 为 null 时兜底成空页，页面展示空态而非崩溃
    if (!data) {
      return { items: [], total: 0, page: query.page ?? 1, size: query.size ?? 20 }
    }
    return { ...data, items: data.items ?? [] }
  },

  /** 商品详情：GET /admin/products/{productId} */
  async getProductDetail(productId: string): Promise<AdminProductDetailResponse> {
    const raw = await apiClient.get<unknown>(ADMIN_PRODUCT_ENDPOINTS.detail(productId))
    return unwrapEnvelope<AdminProductDetailResponse>(raw)
  },

  /**
   * 新增商品草稿：POST /admin/products
   *
   * 成功为 **201**，响应体是 `AdminProductDetailResponse`，其中 `status` 恒为 `DRAFT`
   * （契约里没有 `status` 字段，后端写死草稿）。
   */
  async createProduct(payload: CreateProductPayload): Promise<AdminProductDetailResponse> {
    const raw = await apiClient.post<unknown>(ADMIN_PRODUCT_ENDPOINTS.create, payload)
    return unwrapEnvelope<AdminProductDetailResponse>(raw)
  },

  /**
   * 编辑商品（部分更新）：PATCH /admin/products/{productId}
   *
   * 语义见 `UpdateProductPayload`：不传 = 不修改，传 `null` = 清空。
   * `version` 取该商品当前的 `mysqlVersion`（字段名不同，但就是同一个乐观锁列）。
   *
   * ⚠️ **`brandId` 必须每次都带**（无品牌传 `null`）。这不是契约要求，而是绕开后端缺陷：
   * `JdbcProductWriteRepository.findForUpdate` 先 `getLong("brand_id")` 取值，
   * 之后又读了 `id` / `category_id`，等执行 `resultSet.wasNull()` 时判定的已经是
   * `category_id`；于是「商品当前 `brand_id` 为 NULL」会被读成 `0`。
   * 若请求体此刻又没带 `brandId` 键，`UPDATE` 就会把 `brand_id` 写成 0，
   * 撞上 `fk_mall_product_brand` 外键约束 → 后端返回 `ERR-017 Unexpected server error.`。
   * 带上 `brandId`（值不变也无妨）会走 `brandIdSpecified` 分支，从而规避该问题。
   */
  async updateProduct(
    productId: string,
    payload: UpdateProductPayload,
  ): Promise<AdminProductDetailResponse> {
    const raw = await apiClient.patch<unknown>(
      ADMIN_PRODUCT_ENDPOINTS.update(productId),
      serializeUpdatePayload(payload),
      { headers: { 'Content-Type': 'application/json' } },
    )
    return unwrapEnvelope<AdminProductDetailResponse>(raw)
  },

  /**
   * 状态流转：PATCH /admin/products/{productId}/status
   *
   * `version` 取该商品的 `mysqlVersion`；只有 4 条合法边（见 `PRODUCT_STATUS_TRANSITIONS`）。
   * 转 `ON_SALE` 时后端还会做发布前置校验（分类启用 / 生效主图 / 可售 SKU），
   * 不满足则返回 `ERR-007`，message 以 `Product cannot be published:` 开头。
   */
  async changeProductStatus(
    productId: string,
    payload: ChangeProductStatusPayload,
  ): Promise<ProductStatusChangeResponse> {
    const raw = await apiClient.patch<unknown>(
      ADMIN_PRODUCT_ENDPOINTS.changeStatus(productId),
      payload,
    )
    return unwrapEnvelope<ProductStatusChangeResponse>(raw)
  },
}

export default adminProductApi
