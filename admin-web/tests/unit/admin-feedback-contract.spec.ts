import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  formatFeedbackCategoryTag,
  resolveFeedbackActionNotice,
  DEMO_ANNOTATION_SUMMARY,
} from '@/views/cs/feedback-data'
import { adminFeedbackApi } from '@/api/admin-feedback'

describe('B17 反馈标注领域契约测试 (feedback.html)', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('B17 反馈标注路由应正确注册并对齐原型元数据', () => {
    const feedbackRoute = children.find((r) => r.path === '/cs/feedback')
    expect(feedbackRoute).toBeDefined()
    expect(feedbackRoute?.meta?.title).toBe('反馈标注')
    expect(feedbackRoute?.meta?.prototypePage).toBe('feedback.html')
    expect(feedbackRoute?.meta?.prototypeGroup).toBe('客服与质量')
  })

  it('5 大核心归因分类应具备完备的标签映射与闭环路由导流', () => {
    const gap = formatFeedbackCategoryTag('KNOWLEDGE_GAP')
    expect(gap.label).toBe('知识缺失')
    expect(gap.tagClass).toBe('tag--amber')
    expect(gap.targetRoute).toBe('/knowledge/sources')
    expect(gap.targetActionLabel).toContain('知识库')

    const retrieval = formatFeedbackCategoryTag('RETRIEVAL_ERROR')
    expect(retrieval.label).toBe('检索召回错误')
    expect(retrieval.tagClass).toBe('tag--red')
    expect(retrieval.targetRoute).toBe('/cs/golden-set')

    const quality = formatFeedbackCategoryTag('QUALITY_ISSUE')
    expect(quality.label).toBe('回答质量差')
    expect(quality.targetRoute).toBe('/governance/models')

    const conflict = formatFeedbackCategoryTag('DATA_CONFLICT')
    expect(conflict.label).toBe('数据冲突')
    expect(conflict.targetRoute).toBe('/catalog/products')

    const invalid = formatFeedbackCategoryTag('INVALID')
    expect(invalid.label).toBe('无效反馈')
    expect(invalid.targetRoute).toBe('/governance/health')

    const unassigned = formatFeedbackCategoryTag(undefined)
    expect(unassigned.label).toBe('未归类')
  })

  it('标注成功后的操作通知文案应与原型提示一致', () => {
    expect(resolveFeedbackActionNotice('KNOWLEDGE_GAP')).toContain('补充任务')
    expect(resolveFeedbackActionNotice('RETRIEVAL_ERROR')).toContain('黄金集')
    expect(resolveFeedbackActionNotice('QUALITY_ISSUE')).toContain('Prompt 优化')
    expect(resolveFeedbackActionNotice('DATA_CONFLICT')).toContain('通知运营核对')
    expect(resolveFeedbackActionNotice('INVALID')).toBe('已标注：无效反馈')
  })

  it('原型已标注基线统计应符合 12 条已标注分布', () => {
    expect(DEMO_ANNOTATION_SUMMARY.totalDone).toBe(12)
    expect(DEMO_ANNOTATION_SUMMARY.knowledgeGap).toBe(5)
    expect(DEMO_ANNOTATION_SUMMARY.retrievalError).toBe(3)
    expect(DEMO_ANNOTATION_SUMMARY.dataConflict).toBe(2)
    expect(DEMO_ANNOTATION_SUMMARY.invalid).toBe(2)
  })

  it('adminFeedbackApi 应提供获取列表、统计、标注与撤销的完整契约', async () => {
    expect(typeof adminFeedbackApi.getFeedbacks).toBe('function')
    expect(typeof adminFeedbackApi.getStats).toBe('function')
    expect(typeof adminFeedbackApi.annotate).toBe('function')
    expect(typeof adminFeedbackApi.reset).toBe('function')

    const stats = await adminFeedbackApi.getStats()
    expect(stats.pendingCount).toBeGreaterThanOrEqual(0)
    expect(stats.categoryDistribution).toBeDefined()
  })
})
