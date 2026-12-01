import { httpClient } from '@/api/http/client'
import { runtimeConfig } from '@/app/runtime-config'
import type { CategoryNode, PageResult, ProductDetail, ProductQuery, ProductSummary } from './catalog.types'
import { mapPublicProductSearch, type PublicProductSearchDto } from './product-search.mapper'

/** 无关键词的目录浏览剔除检索专属字段，避免把 q、mode、库存投影筛选传给普通商品列表。 */
function catalogParams(query: ProductQuery = {}) {
  const { q: _keyword, mode: _mode, onlyInStock: _stock, ...params } = query
  return params
}

function searchParams(query: ProductQuery) {
  const params: Record<string, string | number | boolean | undefined> = {
    q: query.q,
    categoryId: query.categoryId,
    brand: query.brand,
    minPrice: query.minPrice,
    maxPrice: query.maxPrice,
    sort: query.sort,
    page: query.page,
    size: query.size,
    mode: query.mode,
  }
  if (query.onSaleOnly != null) params.onSaleOnly = query.onSaleOnly
  if (query.onlyInStock != null) params.onlyInStock = query.onlyInStock
  return params
}

export function fetchCategoryTree(signal?: AbortSignal) {
  // Public GET /api/v1/categories — enable VITE_USE_REAL_CATEGORY_API to hit the backend.
  return httpClient.get<CategoryNode[], CategoryNode[]>('/categories', {
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:categories',
    authMode: 'none',
  })
}

export function fetchBrands(signal?: AbortSignal) {
  // Public GET /api/v1/brands — enable VITE_USE_REAL_PRODUCT_API to hit the backend.
  return httpClient.get<string[], string[]>('/brands', {
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:brands',
    authMode: 'none',
  })
}

/** MySQL catalog browse (`GET /products`). Keyword hybrid search stays on `/search/products`. */
export function listProducts(query: ProductQuery = {}, signal?: AbortSignal) {
  return httpClient.get<PageResult<ProductSummary>, PageResult<ProductSummary>>('/products', {
    params: catalogParams(query),
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:products',
    authMode: 'none',
  })
}

/** 有非空关键词才走检索接口；空关键词回到商品浏览，检索故障不会自动换成全表目录查询。 */
export function searchProducts(query: ProductQuery = {}, signal?: AbortSignal) {
  const keyword = query.q?.trim()
  if (keyword) {
    // Day34D：GET /search/products。ES 503 / 限流 429 不重试扫 MySQL（retry=0）。
    // 未开 VITE_USE_REAL_SEARCH_API 时由 MSW 承接；开启后走 Vite 代理真实后端。
    return httpClient
      .get<PublicProductSearchDto, PublicProductSearchDto>('/search/products', {
        params: searchParams(query),
        signal,
        cancelPrevious: true,
        requestKey: 'catalog:search',
        authMode: 'none',
        retry: 0,
      })
      .then((dto) => mapPublicProductSearch(dto))
  }
  return listProducts(query, signal)
}

/** Dev-only MSW ES-down simulation; disabled when real search bypass is on. */
export function canSimulateSearchEsDown() {
  return runtimeConfig.VITE_ENABLE_MOCK && !runtimeConfig.VITE_USE_REAL_SEARCH_API
}

export function fetchProductDetail(id: string, signal?: AbortSignal) {
  return httpClient.get<ProductDetail | null, ProductDetail | null>(
    `/products/${encodeURIComponent(id)}`,
    { signal, authMode: 'none' },
  )
}

export async function fetchHomeProducts(signal?: AbortSignal) {
  const res = await listProducts({ onSaleOnly: true, size: 8, sort: 'relevance' }, signal)
  return res.items
}
