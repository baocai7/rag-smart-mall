/**
 * @module api/recommend
 * 商品推荐 API 兼容出口，转发自推荐领域 API（`@/api/domains/recommend/recommend.api`）。
 */
export {
  fetchHomeRecommendations,
  type RecommendItem,
} from '@/api/domains/recommend/recommend.api'
