/**
 * B26 搜索分析领域契约与原型基线常量
 * 对照原型 mall-ui-prototype/admin/analytics.html
 */

export const SEARCH_DATA_THRESHOLD = 500

export interface HotQueryItem {
  query: string
  count: number | string
  noResults: string
}

export interface ZeroResultQueryItem {
  query: string
  count: number | string
  suggestion: string
}

export interface SearchOutcomeMeta {
  label: string
  tagClass: string
  type: 'success' | 'warning' | 'danger' | 'info'
}

/**
 * 原型基线模拟热门查询词 Top 10
 */
export const DEMO_HOT_QUERIES: HotQueryItem[] = [
  { query: '智听 Pro', count: 84, noResults: '0%' },
  { query: '机械键盘', count: 52, noResults: '0%' },
  { query: '降噪耳机', count: 41, noResults: '2.4%' },
  { query: 'Type-C 数据线', count: 35, noResults: '0%' },
  { query: '手机壳', count: 28, noResults: '3.6%' },
]

/**
 * 原型基线模拟零结果查询（需优化）
 */
export const DEMO_ZERO_RESULT_QUERIES: ZeroResultQueryItem[] = [
  { query: '游戏掌机', count: 19, suggestion: '建议扩充数码品类或配置同义词' },
  { query: '蓝牙音箱', count: 14, suggestion: '建议引入知识库关联推荐' },
  { query: '机械表', count: 12, suggestion: '建议核对类目上下架规则' },
]

// 结构预览用固定漏斗数字，不由搜索遥测查询计算。
export const DEMO_PREVIEW_METRICS = {
  todaySearches: 62,
  searchClickRate: '68.5%',
  clickCartRate: '24.3%',
}

/**
 * 校验搜索数据是否已达开放阈值（>= 500）
 */
export function isSearchThresholdReached(
  totalSearches: number,
  threshold = SEARCH_DATA_THRESHOLD,
): boolean {
  return totalSearches >= threshold
}

/**
 * 格式化搜索结果状态标签
 */
export function formatSearchOutcomeTag(outcome: string): SearchOutcomeMeta {
  switch (outcome) {
    case 'HIT':
      return { label: '命中', tagClass: 'tag--green', type: 'success' }
    case 'NO_RESULTS':
      return { label: '零结果', tagClass: 'tag--amber', type: 'warning' }
    case 'DEGRADED':
      return { label: '降级', tagClass: 'tag--red', type: 'danger' }
    case 'SEARCH_UNAVAILABLE':
      return { label: '服务不可用', tagClass: 'tag--red', type: 'danger' }
    default:
      return { label: outcome || '未知', tagClass: 'tag--gray', type: 'info' }
  }
}

/**
 * 格式化检索召回模式展示文案
 */
export function formatSearchModeLabel(mode: string): string {
  switch (mode) {
    case 'HYBRID':
      return '混合召回 (HYBRID)'
    case 'BM25':
      return '文本分词 (BM25)'
    case 'KNN':
      return '向量召回 (KNN)'
    default:
      return mode || '默认'
  }
}

/**
 * 计算零结果率百分比
 */
export function calculateZeroResultRate(totalSearches: number, totalNoResults: number): string {
  if (!totalSearches || totalSearches <= 0) return '0.0%'
  return ((totalNoResults / totalSearches) * 100).toFixed(1) + '%'
}

/**
 * 计算按日趋势中的平均检索耗时
 */
// 对有搜索量的日期做等权平均，未按每日 searches 加权；结果不是全量请求的平均延迟。
export function calculateAverageLatency(
  trends: Array<{ searches: number; averageLatencyMs: number }>,
): string {
  if (!trends || trends.length === 0) return '—'
  const active = trends.filter((t) => t.searches > 0)
  if (active.length === 0) return '0.0 ms'
  const sum = active.reduce((acc, cur) => acc + cur.averageLatencyMs, 0)
  return (sum / active.length).toFixed(1) + ' ms'
}
