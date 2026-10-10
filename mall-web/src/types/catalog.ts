export type CategoryNode = {
  id: string
  /** Stable business code from GET /categories. */
  code: string
  name: string
  /** 1-based depth from backend (max 5). */
  level: number
  children?: CategoryNode[]
}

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
  sort?: SortKey
  page?: number
  size?: number
}

export type PageResult<T> = {
  items: T[]
  total: number
  page: number
  size: number
  suggest?: string[]
  degraded?: boolean
  message?: string
  traceId?: string
}
