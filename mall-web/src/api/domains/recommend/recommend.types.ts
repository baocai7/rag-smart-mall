import type { ProductSummary } from '@/types/catalog'

/** 推荐栏展示频道；具体来源和理由取决于接口或本地目录编排，类型本身不证明推荐算法。 */
export type RecommendChannel = 'POPULAR' | 'NEW' | 'SCENE' | 'SESSION'

export interface RecommendItem {
  product: ProductSummary
  reason: string
  channel: RecommendChannel
}
