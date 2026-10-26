import { beforeEach, describe, expect, it } from 'vitest'
import { adminFeedbackApi, ANNOTATION_CATEGORY_MAP } from '@/api/admin-feedback'

describe('Admin CS 反馈标注 (B17)', () => {
  beforeEach(() => {
    adminFeedbackApi.resetMockState()
  })

  it('getFeedbacks 默认返回全部反馈，并支持按 PENDING / ANNOTATED 状态过滤', async () => {
    const all = await adminFeedbackApi.getFeedbacks()
    expect(all.length).toBeGreaterThanOrEqual(5)

    const pending = await adminFeedbackApi.getFeedbacks('PENDING')
    expect(pending.every((item) => item.status === 'PENDING')).toBe(true)

    const done = await adminFeedbackApi.getFeedbacks('ANNOTATED')
    expect(done.every((item) => item.status === 'ANNOTATED')).toBe(true)

    expect(all.length).toBe(pending.length + done.length)
  })

  it('annotate 能够将待标注反馈标记为指定类别并记录操作人与时间', async () => {
    const updated = await adminFeedbackApi.annotate('fb-101', {
      category: 'KNOWLEDGE_GAP',
      annotator: '知识库专员',
    })

    expect(updated.status).toBe('ANNOTATED')
    expect(updated.annotationCategory).toBe('KNOWLEDGE_GAP')
    expect(updated.annotator).toBe('知识库专员')
    expect(updated.annotatedAt).toBeTruthy()

    const pendingAfter = await adminFeedbackApi.getFeedbacks('PENDING')
    expect(pendingAfter.some((item) => item.id === 'fb-101')).toBe(false)
  })

  it('reset 能够撤销已标注状态，退回 PENDING 待办队列', async () => {
    await adminFeedbackApi.annotate('fb-102', { category: 'DATA_CONFLICT' })
    const resetResult = await adminFeedbackApi.reset('fb-102')

    expect(resetResult.status).toBe('PENDING')
    expect(resetResult.annotationCategory).toBeUndefined()
    expect(resetResult.annotator).toBeUndefined()
    expect(resetResult.annotatedAt).toBeUndefined()

    const pending = await adminFeedbackApi.getFeedbacks('PENDING')
    expect(pending.some((item) => item.id === 'fb-102')).toBe(true)
  })

  it('getStats 准确统计待标注、已标注及 5 大核心类别分布', async () => {
    const statsBefore = await adminFeedbackApi.getStats()
    expect(statsBefore.pendingCount).toBe(3)
    expect(statsBefore.annotatedCount).toBe(2)
    expect(statsBefore.categoryDistribution.INVALID).toBe(1)
    expect(statsBefore.categoryDistribution.KNOWLEDGE_GAP).toBe(1)

    await adminFeedbackApi.annotate('fb-103', { category: 'QUALITY_ISSUE' })

    const statsAfter = await adminFeedbackApi.getStats()
    expect(statsAfter.pendingCount).toBe(2)
    expect(statsAfter.annotatedCount).toBe(3)
    expect(statsAfter.categoryDistribution.QUALITY_ISSUE).toBe(1)
  })

  it('不存在的反馈 ID 标注或重置时正确抛出错误', async () => {
    await expect(
      adminFeedbackApi.annotate('fb-not-exist', { category: 'INVALID' }),
    ).rejects.toThrow('未找到反馈记录 #fb-not-exist')

    await expect(
      adminFeedbackApi.reset('fb-not-exist'),
    ).rejects.toThrow('未找到反馈记录 #fb-not-exist')
  })

  it('ANNOTATION_CATEGORY_MAP 包含完整的五大类目定义与系统流转路由', () => {
    const keys = Object.keys(ANNOTATION_CATEGORY_MAP)
    expect(keys).toEqual([
      'KNOWLEDGE_GAP',
      'RETRIEVAL_ERROR',
      'QUALITY_ISSUE',
      'DATA_CONFLICT',
      'INVALID',
    ])
    expect(ANNOTATION_CATEGORY_MAP.KNOWLEDGE_GAP.targetRoute).toBe('/knowledge/sources')
    expect(ANNOTATION_CATEGORY_MAP.QUALITY_ISSUE.targetRoute).toBe('/governance/models')
  })

  it('反馈列表包含关联客服工单 #C-8821 的点踩反馈记录，支持工单台聚焦标注', async () => {
    const feedbacks = await adminFeedbackApi.getFeedbacks()
    const ticketFeedback = feedbacks.find((item) => item.ticketId === 'C-8821')
    expect(ticketFeedback).toBeDefined()
    expect(ticketFeedback?.id).toBe('fb-101')
    expect(ticketFeedback?.question).toContain('智听 Pro')
    expect(ticketFeedback?.status).toBe('PENDING')
  })
})
