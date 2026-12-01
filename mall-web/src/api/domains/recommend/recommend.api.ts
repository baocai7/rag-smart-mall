import { runtimeConfig } from '@/app/runtime-config'
import { httpClient } from '@/api/http/client'
import type { PageResult, ProductSummary } from '@/types/catalog'
import { composeHomeRecommendations } from './recommend.mapper'
import type { RecommendItem } from './recommend.types'

export type { RecommendItem } from './recommend.types'

/**
 * Home rails: POPULAR / NEW / SCENE / SESSION only (no CF).
 * When product API is real, compose from `GET /products` so demo IDs never hit the backend.
 * Otherwise keep MSW `GET /recommendations/home`.
 */
/** 真实商品模式从目录拼装推荐栏，并无独立推荐模型调用；另一分支请求推荐接口，由运行环境决定承接方。 */
export async function fetchHomeRecommendations(signal?: AbortSignal) {
  if (runtimeConfig.VITE_USE_REAL_PRODUCT_API) {
    // Own requestKey — do not cancel HomePage `catalog:products`.
    const page = await httpClient.get<PageResult<ProductSummary>, PageResult<ProductSummary>>(
      '/products',
      {
        params: { onSaleOnly: true, size: 8, sort: 'relevance', page: 1 },
        signal,
        cancelPrevious: true,
        requestKey: 'recommend:catalog-compose',
        authMode: 'none',
      },
    )
    return composeHomeRecommendations(page.items || [])
  }
  return httpClient.get<RecommendItem[], RecommendItem[]>('/recommendations/home', {
    signal,
    cancelPrevious: true,
    requestKey: 'recommend:home',
  })
}
