import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminQualityApi } from '@/api/admin-quality'
import {
  DEMO_GOLDEN_DATASETS,
  DEMO_BASELINE_TEST_CASES,
  DEMO_LAST_EVAL_RUN,
  formatCaseResultTag,
  calculatePassRate,
} from '@/views/cs/golden-set-data'
import {
  DEMO_RAG_METRICS,
  DEMO_INTENT_DISTRIBUTIONS,
  DEMO_DEGRADATION_EVENTS,
  formatDegradationStatusTag,
  formatProgressWidth,
} from '@/views/cs/quality-data'

describe('Admin RAG 质量度量与黄金问题集 (B18/B19)', () => {
  describe('路由元数据与原型对齐', () => {
    it('正确挂载 B18 RAG 质量报表路由且元数据对齐 quality.html', () => {
      const mainRoute = routes.find((r) => r.path === '/')
      expect(mainRoute).toBeDefined()
      const qualityRoute = mainRoute?.children?.find((c) => c.path === '/cs/quality')
      expect(qualityRoute).toBeDefined()
      expect(qualityRoute?.meta?.title).toBe('RAG 质量报表')
      expect(qualityRoute?.meta?.prototypePage).toBe('quality.html')
      expect(qualityRoute?.meta?.prototypeGroup).toBe('客服与质量')
    })

    it('正确挂载 B19 黄金问题集路由且元数据对齐 golden-set.html', () => {
      const mainRoute = routes.find((r) => r.path === '/')
      expect(mainRoute).toBeDefined()
      const goldenRoute = mainRoute?.children?.find((c) => c.path === '/cs/golden-set')
      expect(goldenRoute).toBeDefined()
      expect(goldenRoute?.meta?.title).toBe('黄金问题集')
      expect(goldenRoute?.meta?.prototypePage).toBe('golden-set.html')
      expect(goldenRoute?.meta?.prototypeGroup).toBe('客服与质量')
    })
  })

  describe('B19 黄金问题集领域助手函数与数据契约', () => {
    it('预设基准数据集与测试用例结构完整', () => {
      expect(DEMO_GOLDEN_DATASETS.length).toBeGreaterThanOrEqual(3)
      const v5 = DEMO_GOLDEN_DATASETS.find((d) => d.id === 'set-v5')
      expect(v5?.name).toBe('商城问答黄金集 v5')
      expect(v5?.frozen).toBe(true)
      expect(v5?.totalCases).toBe(120)

      expect(DEMO_BASELINE_TEST_CASES.length).toBeGreaterThanOrEqual(5)
      expect(DEMO_LAST_EVAL_RUN.evalId).toBe('EVAL-20260901-03')
      expect(DEMO_LAST_EVAL_RUN.recallAt10).toBe(0.912)
    })

    it('formatCaseResultTag 正确映射 PASS、FAIL 和其他状态标签', () => {
      expect(formatCaseResultTag('PASS')).toEqual({ label: '通过', tagClass: 'tag--green' })
      expect(formatCaseResultTag('FAIL')).toEqual({ label: '失败', tagClass: 'tag--red' })
      expect(formatCaseResultTag('PENDING')).toEqual({ label: '排队中', tagClass: 'tag--amber' })
    })

    it('calculatePassRate 正确计算百分比', () => {
      expect(calculatePassRate(115, 120)).toBe('95.8%')
      expect(calculatePassRate(0, 10)).toBe('0.0%')
      expect(calculatePassRate(5, 0)).toBe('0.0%')
    })
  })

  describe('B18 RAG 质量报表领域助手函数与数据契约', () => {
    it('预设度量指标、意图分布与告警事件基线完整', () => {
      expect(DEMO_RAG_METRICS.totalAnswers).toBe(1842)
      expect(DEMO_RAG_METRICS.citationHitRate).toBe(96.2)
      expect(DEMO_RAG_METRICS.boundaryRejectionRate).toBe(1.2)
      expect(DEMO_RAG_METRICS.p95FirstTokenLatency).toBe(1.8)

      expect(DEMO_INTENT_DISTRIBUTIONS.length).toBeGreaterThanOrEqual(5)
      expect(DEMO_DEGRADATION_EVENTS.length).toBeGreaterThanOrEqual(2)
    })

    it('formatDegradationStatusTag 正确返回恢复与告警样式', () => {
      expect(formatDegradationStatusTag('RESOLVED')).toEqual({ label: '已恢复', tagClass: 'tag--green' })
      expect(formatDegradationStatusTag('ACTIVE')).toEqual({ label: '告警中', tagClass: 'tag--red' })
    })

    it('formatProgressWidth 将浮点数转换为进度条宽度百分比', () => {
      expect(formatProgressWidth(0.912)).toBe('91.2%')
      expect(formatProgressWidth(0.847)).toBe('84.7%')
      expect(formatProgressWidth(1)).toBe('100%')
      expect(formatProgressWidth(0)).toBe('0%')
    })
  })

  describe('Admin Quality API 契约与回退行为', () => {
    it('getDatasets 返回冻结基准数据集与当前使用状态', async () => {
      const datasets = await adminQualityApi.getDatasets()
      expect(datasets.length).toBeGreaterThanOrEqual(3)
      const v5 = datasets.find((d) => d.id === 'set-v5')
      expect(v5).toBeDefined()
      expect(v5?.name).toBe('商城问答黄金集 v5')
      expect(v5?.frozen).toBe(true)
      expect(v5?.status).toBe('ACTIVE')
    })

    it('getTestCases 返回用例列表、期望行为与最近测试结果', async () => {
      const cases = await adminQualityApi.getTestCases('set-v5')
      expect(cases.length).toBe(5)
      expect(cases.some((c) => c.caseNo === '001' && c.lastResult === 'PASS')).toBe(true)
      expect(cases.some((c) => c.caseNo === '003' && c.lastResult === 'FAIL')).toBe(true)
      const failedCase = cases.find((c) => c.caseNo === '003')
      expect(failedCase?.failureReason).toContain('检索召回了 FAQ 旧版本块')
    })

    it('runEvaluation 触发自动化评测调度并输出 Recall@10 与失败归因', async () => {
      const res = await adminQualityApi.runEvaluation('set-v5')
      expect(res.evalId).toContain('EVAL-')
      expect(res.recallAt10).toBe(0.912)
      expect(res.passedCases).toBe(115)
      expect(res.totalCases).toBe(120)
      expect(res.failureAnalysis).toContain('#003')
    })

    it('createDataset 能够创建草稿状态的新基准数据集', async () => {
      const created = await adminQualityApi.createDataset({
        name: '家电数码问答黄金集 v1',
        description: '针对 3C 类目的基准测试集',
      })
      expect(created.id).toContain('set-custom-')
      expect(created.name).toBe('家电数码问答黄金集 v1')
      expect(created.status).toBe('DRAFT')
      expect(created.frozen).toBe(false)
    })

    it('getQualityMetrics 支持今日、近 7 天、近 30 天时间范围切换', async () => {
      const today = await adminQualityApi.getQualityMetrics('today')
      expect(today.totalAnswers).toBe(1842)
      expect(today.citationHitRate).toBe(96.2)
      expect(today.p95FirstTokenLatency).toBe(1.8)

      const sevenDays = await adminQualityApi.getQualityMetrics('7d')
      expect(sevenDays.totalAnswers).toBe(12480)
      expect(sevenDays.citationHitRate).toBe(95.8)
    })

    it('getIntentDistribution 与 getDegradationEvents 返回意图聚类与系统自愈日志', async () => {
      const intents = await adminQualityApi.getIntentDistribution()
      expect(intents.length).toBeGreaterThanOrEqual(4)
      expect(intents.some((i) => i.intent === '商品选购建议')).toBe(true)

      const events = await adminQualityApi.getDegradationEvents()
      expect(events.length).toBeGreaterThanOrEqual(3)
      expect(events.some((e) => e.eventName.includes('Embedding API'))).toBe(true)
    })

    it('getTestCases 包含对齐原型 #003 的失败案例（K87 键盘背光），支持从反馈标注按关键词定位', async () => {
      const cases = await adminQualityApi.getTestCases('set-v5')
      expect(cases.length).toBeGreaterThanOrEqual(5)
      const case003 = cases.find((c) => c.caseNo === '003')
      expect(case003).toBeDefined()
      expect(case003?.question).toContain('K87')
      expect(case003?.lastResult).toBe('FAIL')
      expect(case003?.expectedSource).toContain('说明书')
    })
  })
})
