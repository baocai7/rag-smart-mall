import { demoProductDetails } from '@/mocks/demo-data'
import type { ProductSummary } from '@/types/catalog'
import { delay } from './http'

/** 首页精选条目：商品 + 规则来源（对应后端 GET /api/v1/recommendations/home） */
export interface RecommendItem {
  product: ProductSummary
  /** 推荐理由只来自热门、新品、场景规则或当前会话显式需求。 */
  reason: string
  channel: 'POPULAR' | 'NEW' | 'SCENE'
}

/**
 * UI 阶段的确定性规则数据，不读取或模拟用户浏览行为。
 * 正式后端从热门、新品、场景规则或当前 AI 会话显式需求生成结果。
 */
export async function fetchHomeRecommendations(): Promise<RecommendItem[]> {
  await delay()
  const onSale = demoProductDetails.filter((p) => p.onSale)
  const channels: RecommendItem['channel'][] = ['POPULAR', 'NEW', 'SCENE']
  const reasons = ['近期热门商品', '本期新品推荐', '适合当前购物场景']

  return onSale.slice(0, 6).map((product, index) => ({
    product,
    reason: reasons[index % reasons.length],
    channel: channels[index % channels.length],
  }))
}

/** 导购候选过滤（AI 导购模式用，模拟"向量召回 + 条件过滤"结果） */
export function filterGuideCandidates(opts: {
  categoryNames?: string[]
  budgetMax?: number
  budgetMin?: number
  keywords?: string[]
}) {
  return demoProductDetails.filter((p) => {
    if (!p.onSale) return false
    if (opts.categoryNames?.length && !opts.categoryNames.includes(p.categoryName)) return false
    const price = Number(p.price)
    if (opts.budgetMax !== undefined && price > opts.budgetMax) return false
    if (opts.budgetMin !== undefined && price < opts.budgetMin) return false
    return true
  })
}
