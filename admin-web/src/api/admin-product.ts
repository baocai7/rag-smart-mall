import apiClient from './apiClient'
import { ADMIN_PRODUCT_ENDPOINTS } from './endpoints'
import type { AdminProductListQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 商品目录接口（**只读**）。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 后端当前只开放两个 GET：
 * - `GET /admin/products`      分页列表（q / categoryId / status / page / size）
 * - `GET /admin/products/{id}` 商品详情（含媒体、SKU、规格轴）
 *
 * ⚠️ **没有**商品的增 / 改 / 删 / 上下架 / 索引同步接口，
 * 故页面侧只做「列表 + 详情」展示，不提供任何写操作。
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
}

export default adminProductApi
