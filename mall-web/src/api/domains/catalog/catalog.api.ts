import { httpClient } from '@/api/http/client'
import type { CategoryNode, PageResult, ProductDetail, ProductQuery, ProductSummary } from './catalog.types'

export function fetchCategoryTree(signal?: AbortSignal) {
  return httpClient.get<CategoryNode[], CategoryNode[]>('/categories', {
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:categories',
  })
}

export function fetchBrands(signal?: AbortSignal) {
  return httpClient.get<string[], string[]>('/brands', {
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:brands',
  })
}

export function searchProducts(query: ProductQuery = {}, signal?: AbortSignal) {
  return httpClient.get<PageResult<ProductSummary>, PageResult<ProductSummary>>('/search', {
    params: query,
    signal,
    cancelPrevious: true,
    requestKey: 'catalog:search',
  })
}

export function fetchProductDetail(id: string, signal?: AbortSignal) {
  return httpClient.get<ProductDetail | null, ProductDetail | null>(
    `/products/${encodeURIComponent(id)}`,
    { signal },
  )
}

export async function fetchHomeProducts(signal?: AbortSignal) {
  const res = await searchProducts({ onSaleOnly: true, size: 8, sort: 'relevance' }, signal)
  return res.items
}
