import { describe, expect, it } from 'vitest'
import { adminQualityApi } from '@/api/admin-quality'

describe('Admin RAG 质量度量与黄金问题集 (B18/B19)', () => {
  it('getDatasets 返回冻结基准数据集与当前使用状态', async () => {
    const datasets = await adminQualityApi.getDatasets()
    expect(datasets.length).toBeGreaterThanOrEqual(3)
    const v5 = datasets.find(d => d.id === 'set-v5')
    expect(v5).toBeDefined()
    expect(v5?.name).toBe('商城问答黄金集 v5')
    expect(v5?.frozen).toBe(true)
    expect(v5?.status).toBe('ACTIVE')
  })

  it('getTestCases 返回用例列表、期望行为与最近测试结果', async () => {
    const cases = await adminQualityApi.getTestCases('set-v5')
    expect(cases.length).toBe(5)
    expect(cases.some(c => c.caseNo === '001' && c.lastResult === 'PASS')).toBe(true)
    expect(cases.some(c => c.caseNo === '003' && c.lastResult === 'FAIL')).toBe(true)
    const failedCase = cases.find(c => c.caseNo === '003')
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
    expect(intents.some(i => i.intent === '商品选购建议')).toBe(true)

    const events = await adminQualityApi.getDegradationEvents()
    expect(events.length).toBeGreaterThanOrEqual(3)
    expect(events.some(e => e.eventName.includes('Embedding API'))).toBe(true)
  })
})
