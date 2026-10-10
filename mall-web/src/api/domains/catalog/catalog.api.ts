import { httpClient } from '@/api/http/client'
import type { CategoryNode, PageResult, ProductDetail, ProductQuery, ProductSummary } from './catalog.types'

function catalogParams(query: ProductQuery = {}) {
  const { q: _keyword, ...params } = query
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

export function searchProducts(query: ProductQuery = {}, signal?: AbortSignal) {
  const keyword = query.q?.trim()
  if (keyword) {
    // Day34–35 hybrid search contract; MSW until backend GET /search/products is open.
    // ES 503 不重试扫库：retry=0，由页面展示降级态。
    return httpClient.get<PageResult<ProductSummary>, PageResult<ProductSummary>>('/search/products', {
      params: query,
      signal,
      cancelPrevious: true,
      requestKey: 'catalog:search',
      authMode: 'none',
      retry: 0,
    })
  }
  return listProducts(query, signal)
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
