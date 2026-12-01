/**
 * 管理端 —— 搜索分析与趋势统计接口模块。
 *
 * 提供搜索请求日志分页查询与按日搜索趋势聚合统计接口。
 */

import apiClient from './apiClient'
import {
  ADMIN_SEARCH_ANALYTICS_ENDPOINTS,
  type AdminSearchAnalyticsQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 单条搜索分析记录。
 */
export interface SearchAnalyticsItem {
  /** 记录 ID */
  id: string
  /** 脱敏后的查询指纹 */
  queryFingerprint: string
  /** 搜索结果状态（命中 / 无结果 / 降级等） */
  outcome: string
  /** 检索模式（关键词 / 向量 / 混合等） */
  mode: string
  /** 返回命中条数 */
  hitCount: number
  /** 匹配总数 */
  total: number
  /** 请求耗时（毫秒） */
  latencyMs: number
  /** 链路追踪 ID */
  traceId: string | null
  /** 记录创建时间 */
  createdAt: string
}

/**
 * 搜索分析分页响应数据结构。
 */
export interface SearchAnalyticsPageData {
  /** 当前页记录列表 */
  items: SearchAnalyticsItem[]
  /** 总记录数 */
  total: number
  /** 当前页码 */
  page: number
  /** 每页条数 */
  size: number
}

/**
 * 按日聚合的搜索趋势数据点。
 */
export interface SearchAnalyticsTrendPoint {
  /** 统计日期 */
  date: string
  /** 总搜索次数 */
  searches: number
  /** 无结果次数 */
  noResults: number
  /** 降级次数 */
  degraded: number
  /** 服务不可用次数 */
  unavailable: number
  /** 平均耗时（毫秒） */
  averageLatencyMs: number
}

/**
 * 管理端搜索分析接口集合。
 */
export const adminAnalyticsApi = {
  /**
   * 分页查询搜索分析记录列表。
   *
   * @param query 搜索分析查询参数（分页、结果状态、检索模式等）
   * @returns 分页搜索分析结果
   */
  list(query: AdminSearchAnalyticsQuery = {}) {
    return apiClient
      .get(ADMIN_SEARCH_ANALYTICS_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<SearchAnalyticsPageData>(payload))
  },

  /**
   * 获取指定日期范围内的每日搜索趋势统计。
   *
   * @param from 起始日期（含）
   * @param to 结束日期（含）
   * @returns 按日聚合的趋势数据点列表
   */
  dailyTrends(from: string, to: string) {
    return apiClient
      .get(ADMIN_SEARCH_ANALYTICS_ENDPOINTS.trends(from, to))
      .then((payload) => unwrapEnvelope<SearchAnalyticsTrendPoint[]>(payload))
  },
}
