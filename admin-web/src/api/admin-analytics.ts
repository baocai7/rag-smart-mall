import apiClient from './apiClient'
import {
  ADMIN_SEARCH_ANALYTICS_ENDPOINTS,
  type AdminSearchAnalyticsQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface SearchAnalyticsItem {
  id: string
  queryFingerprint: string
  outcome: string
  mode: string
  hitCount: number
  total: number
  latencyMs: number
  traceId: string | null
  createdAt: string
}

export interface SearchAnalyticsPageData {
  items: SearchAnalyticsItem[]
  total: number
  page: number
  size: number
}

export interface SearchAnalyticsTrendPoint {
  date: string
  searches: number
  noResults: number
  degraded: number
  unavailable: number
  averageLatencyMs: number
}

export const adminAnalyticsApi = {
  list(query: AdminSearchAnalyticsQuery = {}) {
    return apiClient
      .get(ADMIN_SEARCH_ANALYTICS_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<SearchAnalyticsPageData>(payload))
  },

  dailyTrends(from: string, to: string) {
    return apiClient
      .get(ADMIN_SEARCH_ANALYTICS_ENDPOINTS.trends(from, to))
      .then((payload) => unwrapEnvelope<SearchAnalyticsTrendPoint[]>(payload))
  },
}
