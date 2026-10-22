import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  SEARCH_DATA_THRESHOLD,
  DEMO_HOT_QUERIES,
  DEMO_ZERO_RESULT_QUERIES,
  DEMO_PREVIEW_METRICS,
  isSearchThresholdReached,
  formatSearchOutcomeTag,
  formatSearchModeLabel,
  calculateZeroResultRate,
  calculateAverageLatency,
} from '@/views/governance/analytics-data'
import { adminAnalyticsApi } from '@/api/admin-analytics'

describe('B26 搜索分析契约与领域规范', () => {
  it('应当正确挂载路由元数据且对齐原型 analytics.html', () => {
    const mainRoute = routes.find((r) => r.path === '/')
    expect(mainRoute).toBeDefined()
    const analyticsRoute = mainRoute?.children?.find(
      (c) => c.path === '/governance/analytics',
    )
    expect(analyticsRoute).toBeDefined()
    expect(analyticsRoute?.meta?.title).toBe('搜索分析')
    expect(analyticsRoute?.meta?.prototypePage).toBe('analytics.html')
    expect(analyticsRoute?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('数据阈值应严格符合 IA 规范（>= 500 次方为积累完成）', () => {
    expect(SEARCH_DATA_THRESHOLD).toBe(500)
    expect(isSearchThresholdReached(0)).toBe(false)
    expect(isSearchThresholdReached(499)).toBe(false)
    expect(isSearchThresholdReached(500)).toBe(true)
    expect(isSearchThresholdReached(1200)).toBe(true)
  })

  it('搜索结果状态标签与样式映射契约应严谨正确', () => {
    const hit = formatSearchOutcomeTag('HIT')
    expect(hit.label).toBe('命中')
    expect(hit.tagClass).toBe('tag--green')
    expect(hit.type).toBe('success')

    const noRes = formatSearchOutcomeTag('NO_RESULTS')
    expect(noRes.label).toBe('零结果')
    expect(noRes.tagClass).toBe('tag--amber')
    expect(noRes.type).toBe('warning')

    const degraded = formatSearchOutcomeTag('DEGRADED')
    expect(degraded.label).toBe('降级')
    expect(degraded.tagClass).toBe('tag--red')
    expect(degraded.type).toBe('danger')

    const unavailable = formatSearchOutcomeTag('SEARCH_UNAVAILABLE')
    expect(unavailable.label).toBe('服务不可用')
    expect(unavailable.tagClass).toBe('tag--red')

    const fallback = formatSearchOutcomeTag('CUSTOM_STATE')
    expect(fallback.label).toBe('CUSTOM_STATE')
    expect(fallback.tagClass).toBe('tag--gray')
  })

  it('检索模式多路召回展示契约应符合搜索系统定义', () => {
    expect(formatSearchModeLabel('HYBRID')).toContain('混合召回')
    expect(formatSearchModeLabel('BM25')).toContain('文本分词')
    expect(formatSearchModeLabel('KNN')).toContain('向量召回')
    expect(formatSearchModeLabel('UNKNOWN')).toBe('UNKNOWN')
  })

  it('零结果率与多日耗时聚合算法应具备防除以零与精确舍入能力', () => {
    expect(calculateZeroResultRate(0, 0)).toBe('0.0%')
    expect(calculateZeroResultRate(-10, 5)).toBe('0.0%')
    expect(calculateZeroResultRate(200, 25)).toBe('12.5%')
    expect(calculateZeroResultRate(300, 10)).toBe('3.3%')

    expect(calculateAverageLatency([])).toBe('—')
    expect(calculateAverageLatency([{ searches: 0, averageLatencyMs: 0 }])).toBe('0.0 ms')
    expect(
      calculateAverageLatency([
        { searches: 100, averageLatencyMs: 20.2 },
        { searches: 200, averageLatencyMs: 35.8 },
      ]),
    ).toBe('28.0 ms')
  })

  it('原型基线数据集应满足热门词与零结果高拟真展示需求', () => {
    expect(DEMO_HOT_QUERIES.length).toBeGreaterThanOrEqual(5)
    expect(DEMO_HOT_QUERIES.some((q) => q.query.includes('智听 Pro'))).toBe(true)

    expect(DEMO_ZERO_RESULT_QUERIES.length).toBeGreaterThanOrEqual(3)
    expect(DEMO_ZERO_RESULT_QUERIES.some((q) => q.query.includes('游戏掌机'))).toBe(true)

    expect(DEMO_PREVIEW_METRICS.searchClickRate).toBe('68.5%')
    expect(DEMO_PREVIEW_METRICS.clickCartRate).toBe('24.3%')
    expect(DEMO_PREVIEW_METRICS.todaySearches).toBe(62)
  })

  it('应当正确对外暴露 adminAnalyticsApi 检索遥测契约接口', () => {
    expect(typeof adminAnalyticsApi.list).toBe('function')
    expect(typeof adminAnalyticsApi.dailyTrends).toBe('function')
  })
})
