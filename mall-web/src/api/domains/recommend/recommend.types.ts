import type { ProductSummary } from '@/types/catalog'

export type RecommendChannel = 'POPULAR' | 'NEW' | 'SCENE' | 'SESSION'

export interface RecommendItem {
  product: ProductSummary
  reason: string
  channel: RecommendChannel
}
