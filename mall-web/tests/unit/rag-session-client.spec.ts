import { describe, expect, it, vi } from 'vitest'
import { httpClient } from '@/api/http/client'
import type { RagMessagePageDto, RagSessionPageDto } from '@/api/domains/assistant/assistant.types'
import {
  claimServerSession,
  createServerSession,
  deleteServerSession,
  listServerSessionMessages,
  listServerSessions,
  submitAssistantFeedback,
} from '@/api/domains/assistant/assistant.api'

describe('RAG 会话客户端接口 (Day 48 / Day 65)', () => {
  it('listServerSessions 请求 /assistant/sessions 路径与分页参数', async () => {
    const page = {
      items: [
        {
          sessionId: 'ses-101',
          status: 'ACTIVE',
          createdAt: '2026-10-19T10:00:00Z',
        },
      ],
      hasMore: false,
    } satisfies RagSessionPageDto
    const getSpy = vi.spyOn(httpClient, 'get').mockResolvedValueOnce(page as never)

    const res = await listServerSessions(10)
    expect(getSpy).toHaveBeenCalledWith('/assistant/sessions', expect.objectContaining({
      params: { limit: 10 },
    }))
    expect(res.items).toHaveLength(1)
    expect(res.items[0].sessionId).toBe('ses-101')
    expect(res.items[0].title).toBeUndefined()
    expect(res.items[0].productId).toBeUndefined()
  })

  it('createServerSession 提交 productId 与 title', async () => {
    const postSpy = vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      sessionId: 'ses-102',
      title: '机械键盘咨询',
      status: 'ACTIVE',
      productId: '20',
      createdAt: '2026-10-19T11:00:00Z',
      expiresAt: '2026-11-19T11:00:00Z',
    } as never)

    const res = await createServerSession({ productId: '20', title: '机械键盘咨询' })
    expect(postSpy).toHaveBeenCalledWith('/assistant/sessions', {
      productId: '20',
      title: '机械键盘咨询',
    }, expect.anything())
    expect(res.sessionId).toBe('ses-102')
  })

  it('listServerSessionMessages 路径正确编码 sessionId', async () => {
    const page = {
      items: [
        {
          messageId: 'msg-1',
          senderType: 'USER',
          content: '保修期多久？',
          status: 'COMPLETED',
          sequenceNo: 1,
          createdAt: '2026-10-19T11:01:00Z',
          citations: [],
          guidePlanState: 'NONE',
        },
        {
          messageId: 'msg-2', senderType: 'ASSISTANT', content: 'Synthetic historical answer', status: 'COMPLETED', sequenceNo: 2, createdAt: '2026-10-19T11:01:01', guidePlanState: 'NONE',
          citations: [{ ordinal: 1, sourceTitle: 'Synthetic old source', sourceVersion: 1, pageNo: 2, quote: 'Historical source quote', productId: '9223372036854775807' }],
        },
        {
          messageId: 'msg-3', senderType: 'ASSISTANT', content: 'Synthetic unavailable plan', status: 'COMPLETED', sequenceNo: 3, createdAt: '2026-10-19T11:01:02', guidePlanState: 'UNAVAILABLE',
          citations: [{ ordinal: 1, sourceTitle: 'Source without optional snapshot fields' }],
        },
        {
          messageId: 'msg-4', senderType: 'ASSISTANT', content: 'Synthetic historical clarification', status: 'COMPLETED', sequenceNo: 4, createdAt: '2026-10-19T11:01:03', guidePlanState: 'AVAILABLE', guidePlanHistorical: true,
          guidePlan: { outcome: 'CLARIFY', reason: 'MISSING_CATEGORY', guideRound: 2, candidateCount: 0, queryPerformed: false, countScope: 'REVALIDATED_TOP_100_WINDOW', windowFull: false, indexStale: false, questions: [{ topic: 'CATEGORY', text: 'Synthetic category question' }], products: [] }, citations: [],
        },
      ],
      hasMore: false,
    } satisfies RagMessagePageDto
    const getSpy = vi.spyOn(httpClient, 'get').mockResolvedValueOnce(page as never)

    const res = await listServerSessionMessages('ses/103', 20)
    expect(getSpy).toHaveBeenCalledWith('/assistant/sessions/ses%2F103/messages', expect.objectContaining({
      params: { limit: 20 },
    }))
    expect(res.items[0].content).toBe('保修期多久？')
    expect(res.items[0]).toMatchObject({ senderType: 'USER', sequenceNo: 1, status: 'COMPLETED', citations: [], guidePlanState: 'NONE' })
    expect(res.items[0]).not.toHaveProperty('role'); expect(res.items[0]).not.toHaveProperty('seq')
    expect(res.items[1].citations[0]).toEqual(page.items[1].citations[0])
    expect(res.items[2].citations[0].quote).toBeUndefined()
    expect(res.items[2]).not.toHaveProperty('guidePlan')
    expect(res.items[3]).toMatchObject({ guidePlanState: 'AVAILABLE', guidePlanHistorical: true, guidePlan: page.items[3].guidePlan })
  })

  it('deleteServerSession 调用 DELETE 端点', async () => {
    const delSpy = vi.spyOn(httpClient, 'delete').mockResolvedValueOnce(undefined as never)

    await deleteServerSession('ses-104')
    expect(delSpy).toHaveBeenCalledWith('/assistant/sessions/ses-104')
  })

  it('claimServerSession 调用 POST /assistant/sessions/{sessionId}/claim 认领游客会话', async () => {
    const postSpy = vi.spyOn(httpClient, 'post').mockResolvedValueOnce(undefined as never)

    await claimServerSession('ses-guest-105')
    expect(postSpy).toHaveBeenCalledWith('/assistant/sessions/ses-guest-105/claim', {})
  })

  it('submitAssistantFeedback 提交好评 (rating: 1)', async () => {
    const postSpy = vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      feedbackId: 'fb-201',
      messageId: '01HX1234567890ABCDEFGHJKMN',
      rating: 1,
      reason: null,
      comment: null,
      createdAt: '2026-10-20T12:00:00Z',
    } as never)

    const res = await submitAssistantFeedback({
      messageId: '01HX1234567890ABCDEFGHJKMN',
      rating: 1,
    })
    expect(postSpy).toHaveBeenCalledWith(
      '/assistant/feedback',
      {
        messageId: '01HX1234567890ABCDEFGHJKMN',
        rating: 1,
      },
      expect.anything(),
    )
    expect(res.feedbackId).toBe('fb-201')
    expect(res.rating).toBe(1)
  })

  it('submitAssistantFeedback 提交点踩并携带原因与留言 (rating: -1)', async () => {
    const postSpy = vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      feedbackId: 'fb-202',
      messageId: '01HX1234567890ABCDEFGHJKMN',
      rating: -1,
      reason: 'FACTUAL_ERROR',
      comment: '说明书参数有误',
      createdAt: '2026-10-20T12:01:00Z',
    } as never)

    const res = await submitAssistantFeedback({
      messageId: '01HX1234567890ABCDEFGHJKMN',
      rating: -1,
      reason: 'FACTUAL_ERROR',
      comment: '说明书参数有误',
    })
    expect(postSpy).toHaveBeenCalledWith(
      '/assistant/feedback',
      {
        messageId: '01HX1234567890ABCDEFGHJKMN',
        rating: -1,
        reason: 'FACTUAL_ERROR',
        comment: '说明书参数有误',
      },
      expect.anything(),
    )
    expect(res.feedbackId).toBe('fb-202')
    expect(res.reason).toBe('FACTUAL_ERROR')
  })
})
