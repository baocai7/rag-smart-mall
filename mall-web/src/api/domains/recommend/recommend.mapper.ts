import type { ProductSummary } from '@/types/catalog'
import type { RecommendChannel, RecommendItem } from './recommend.types'

const CHANNELS: RecommendChannel[] = ['POPULAR', 'NEW', 'SCENE']

const REASONS: Record<RecommendChannel, string> = {
  POPULAR: '近期热门商品',
  NEW: '本期新品推荐',
  SCENE: '适合当前购物场景',
  SESSION: '依据当前导购会话',
}

/** Compose home rails from public catalog when `/recommendations/home` is unavailable. */
/** 取前六个在售商品轮流分配频道；热门、新品和场景标签是本地编排，不是销量或上新排名证据。 */
export function composeHomeRecommendations(products: ProductSummary[]): RecommendItem[] {
  return products
    .filter((product) => product.onSale)
    .slice(0, 6)
    .map((product, index) => {
      const channel = CHANNELS[index % CHANNELS.length]
      return {
        product,
        reason: product.subtitle || REASONS[channel],
        channel,
      }
    })
}
