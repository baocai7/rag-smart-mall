export type CategoryNode = {
  id: string
  /** Stable business code from GET /categories. */
  code: string
  name: string
  /** 1-based depth from backend (max 5). */
  level: number
  children?: CategoryNode[]
}

/** SKU 的 stockHint 只供展示和交互提示，加购及结算仍需服务端重新核定可售性。 */
export type ProductSku = {
  id: string
  code: string
  specs: Record<string, string>
  price: string
  stockHint: number
  onSale: boolean
}

export type ProductSummary = {
  id: string
  title: string
  brand: string
  price: string
  cover: string
  onSale: boolean
  categoryId: string
  categoryName: string
  subtitle?: string
  defaultSkuId?: string
  /** Search projection hint only; checkout still uses MySQL inventory. */
  stockAvailable?: boolean
}

export type ProductDetail = ProductSummary & {
  images: string[]
  sellingPoints: string[]
  description: string
  usageSummary: string
  specsTable: Array<{ label: string; value: string }>
  skus: ProductSku[]
  specAxes: Array<{ name: string; values: string[] }>
}

export type SortKey = 'relevance' | 'price_asc' | 'price_desc'

export type ProductQuery = {
  q?: string
  categoryId?: string
  brand?: string
  minPrice?: number
  maxPrice?: number
  onSaleOnly?: boolean
  /** Public search filter (Day34); stringified for GET /search/products. */
  onlyInStock?: boolean
  /** Optional BM25 | HYBRID; omit to use server default (BM25 while hybrid gated). */
  mode?: string
  sort?: SortKey
  page?: number
  size?: number
}

/** 检索可返回非精确总数或陈旧索引提示，调用方应连同分页数据保留这些状态。 */
export type PageResult<T> = {
  items: T[]
  total: number
  page: number
  size: number
  suggest?: string[]
  degraded?: boolean
  message?: string
  traceId?: string
  /** Search mode from Day34D: BM25 / HYBRID / BM25_FALLBACK */
  mode?: string
  degradationReason?: string
  indexStale?: boolean
  totalIsExact?: boolean
  hasNext?: boolean
}
