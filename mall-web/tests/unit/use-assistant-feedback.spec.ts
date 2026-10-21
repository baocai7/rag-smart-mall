import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAssistantChat } from '@/composables/useAssistantChat'
import * as assistantApi from '@/api/domains/assistant/assistant.api'

describe('useAssistantChat - submitFeedback 机制', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.restoreAllMocks()
  })

  it('成功提交好评后保持 rating = 1 且状态正常', async () => {
    const spy = vi.spyOn(assistantApi, 'submitAssistantFeedback').mockResolvedValueOnce({
      feedbackId: 'fb-001',
      messageId: 'msg-1',
      rating: 1,
      reason: null,
      comment: null,
      createdAt: '2026-10-21T01:00:00Z',
    })

    const chat = useAssistantChat()
    chat.hydrate([
      { id: 'user-1', role: 'user', text: '你好' },
      { id: 'msg-1', role: 'assistant', text: '您好，有什么可以帮您？' },
    ])

    await chat.submitFeedback('msg-1', 1)

    expect(spy).toHaveBeenCalledWith({
      messageId: 'msg-1',
      rating: 1,
      reason: null,
      comment: null,
    })

    const target = chat.messages.value.find((m) => m.id === 'msg-1')
    expect(target?.feedbackRating).toBe(1)
    expect(target?.feedbackSubmitting).toBe(false)
  })

  it('提交点踩并携带原因与备注', async () => {
    const spy = vi.spyOn(assistantApi, 'submitAssistantFeedback').mockResolvedValueOnce({
      feedbackId: 'fb-002',
      messageId: 'msg-2',
      rating: -1,
      reason: 'FACTUAL_ERROR',
      comment: '参数与官网不符',
      createdAt: '2026-10-21T01:01:00Z',
    })

    const chat = useAssistantChat()
    chat.hydrate([
      { id: 'msg-2', role: 'assistant', text: '这台手机支持 1000W 快充' },
    ])

    await chat.submitFeedback('msg-2', -1, 'FACTUAL_ERROR', '参数与官网不符')

    expect(spy).toHaveBeenCalledWith({
      messageId: 'msg-2',
      rating: -1,
      reason: 'FACTUAL_ERROR',
      comment: '参数与官网不符',
    })

    const target = chat.messages.value.find((m) => m.id === 'msg-2')
    expect(target?.feedbackRating).toBe(-1)
    expect(target?.feedbackReason).toBe('FACTUAL_ERROR')
    expect(target?.feedbackComment).toBe('参数与官网不符')
    expect(target?.feedbackSubmitting).toBe(false)
  })

  it('提交异常时自动回滚原有评分与原因并抛出异常', async () => {
    vi.spyOn(assistantApi, 'submitAssistantFeedback').mockRejectedValueOnce(new Error('网络超时'))

    const chat = useAssistantChat()
    chat.hydrate([
      {
        id: 'msg-3',
        role: 'assistant',
        text: '内容',
        feedbackRating: 1,
        feedbackReason: undefined,
      },
    ])

    await expect(chat.submitFeedback('msg-3', -1, 'NOT_RELEVANT')).rejects.toThrow('网络超时')

    const target = chat.messages.value.find((m) => m.id === 'msg-3')
    expect(target?.feedbackRating).toBe(1)
    expect(target?.feedbackReason).toBeUndefined()
    expect(target?.feedbackSubmitting).toBe(false)
  })

  it('消息不存在时静默跳过', async () => {
    const spy = vi.spyOn(assistantApi, 'submitAssistantFeedback')
    const chat = useAssistantChat()

    await chat.submitFeedback('not-exist', 1)
    expect(spy).not.toHaveBeenCalled()
  })
})
