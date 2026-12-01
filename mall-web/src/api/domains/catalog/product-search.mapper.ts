import type { PageResult, ProductSummary } from '@/types/catalog'

/** Backend `PublicProductSearchResponse` (Day34D) before UI normalization. */
export type PublicProductSearchDto = {
  items?: Array<{
    id?: string
    title?: string
    brand?: string
    price?: string
    cover?: string
    onSale?: boolean
    categoryId?: string
    categoryName?: string
    subtitle?: string | null
    defaultSkuId?: string | null
    stockAvailable?: boolean
  }>
  total?: number
  totalIsExact?: boolean
  page?: number
  size?: number
  hasNext?: boolean
  mode?: string
  degraded?: boolean
  message?: string
  degradationReason?: string | null
  indexStale?: boolean
  suggest?: string[]
}

/** 补齐展示字段并保留降级、索引新鲜度与总数精确性标记；这些默认值不是新增的商品事实。 */
export function mapPublicProductSearch(dto: PublicProductSearchDto): PageResult<ProductSummary> {
  const items: ProductSummary[] = (dto.items ?? []).map((item) => ({
    id: String(item.id ?? ''),
    title: String(item.title ?? ''),
    brand: String(item.brand ?? ''),
    price: String(item.price ?? '0'),
    cover: String(item.cover ?? ''),
    onSale: item.onSale !== false,
    categoryId: String(item.categoryId ?? ''),
    categoryName: String(item.categoryName ?? ''),
    subtitle: item.subtitle ? String(item.subtitle) : undefined,
    defaultSkuId: item.defaultSkuId ? String(item.defaultSkuId) : undefined,
    stockAvailable: item.stockAvailable,
  }))
  return {
    items,
    total: Number(dto.total ?? 0),
    page: Number(dto.page ?? 1),
    size: Number(dto.size ?? items.length),
    suggest: dto.suggest,
    degraded: Boolean(dto.degraded),
    message: dto.message || undefined,
    mode: dto.mode || undefined,
    degradationReason: dto.degradationReason || undefined,
    indexStale: Boolean(dto.indexStale),
    totalIsExact: dto.totalIsExact,
    hasNext: dto.hasNext,
  }
}
