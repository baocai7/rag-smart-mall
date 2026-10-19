import { describe, expect, it, vi } from 'vitest'
import { httpClient } from '@/api/http/client'
import {
  claimServerSession,
  createServerSession,
  deleteServerSession,
  listServerSessionMessages,
  listServerSessions,
} from '@/api/domains/assistant/assistant.api'

describe('RAG 会话客户端接口 (Day 48 / Day 65)', () => {
  it('listServerSessions 请求 /assistant/sessions 路径与分页参数', async () => {
    const getSpy = vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      items: [
        {
          sessionId: 'ses-101',
          title: '降噪耳机咨询',
          status: 'ACTIVE',
          productId: '10',
          createdAt: '2026-10-19T10:00:00Z',
          expiresAt: '2026-11-19T10:00:00Z',
        },
      ],
      hasMore: false,
    } as never)

    const res = await listServerSessions(10)
    expect(getSpy).toHaveBeenCalledWith('/assistant/sessions', expect.objectContaining({
      params: { limit: 10 },
    }))
    expect(res.items).toHaveLength(1)
    expect(res.items[0].sessionId).toBe('ses-101')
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
    const getSpy = vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      items: [
        {
          messageId: 'msg-1',
          role: 'USER',
          content: '保修期多久？',
          status: 'SENT',
          seq: 1,
          createdAt: '2026-10-19T11:01:00Z',
        },
      ],
      hasMore: false,
    } as never)

    const res = await listServerSessionMessages('ses/103', 20)
    expect(getSpy).toHaveBeenCalledWith('/assistant/sessions/ses%2F103/messages', expect.objectContaining({
      params: { limit: 20 },
    }))
    expect(res.items[0].content).toBe('保修期多久？')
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
})
