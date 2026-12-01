/**
 * @module api/catalog
 * 前台商品目录 API 兼容出口，统一转发自商品目录领域 API（`@/api/domains/catalog/catalog.api`）。
 */
export {
  fetchBrands,
  fetchCategoryTree,
  fetchHomeProducts,
  fetchProductDetail,
  listProducts,
  searchProducts,
} from '@/api/domains/catalog/catalog.api'
