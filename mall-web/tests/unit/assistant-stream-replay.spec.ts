import { beforeEach, describe, expect, it, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import * as assistantApi from '@/api/domains/assistant/assistant.api'
import { useAssistantChat } from '@/composables/useAssistantChat'
import type { AssistantSseEvent } from '@/types/assistant'

describe('Assistant Chat SSE Reconnection & Replay Client', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.restoreAllMocks()
  })

  it('replayAssistantStream 携带 Last-Event-ID 请求后端重放路径', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      expect(url).toContain('/assistant/chat/stream/tr-test-123/replay')
      expect(init?.method).toBe('GET')
      const headers = init?.headers as Record<string, string>
      expect(headers['Last-Event-ID']).toBe('evt-005')

      const body = 'event: token\ndata: {"delta":"重放恢复"}\n\n'
      const encoder = new TextEncoder()
      const stream = new ReadableStream<Uint8Array>({
        start(controller) {
          controller.enqueue(encoder.encode(body))
          controller.close()
        },
      })
      return new Response(stream, {
        status: 200,
        headers: { 'Content-Type': 'text/event-stream' },
      })
    })

    const received: AssistantSseEvent[] = []
    await assistantApi.replayAssistantStream('tr-test-123', 'evt-005', (ev) => {
      received.push(ev)
    })

    expect(received.length).toBe(1)
    expect(received[0].type).toBe('token')
    if (received[0].type === 'token') {
      expect(received[0].delta).toBe('重放恢复')
    }
    expect(fetchSpy).toHaveBeenCalled()
  })

  it('流式异常中断且已获取 traceId 时，透明触发重放恢复会话', async () => {
    // 模拟 stream 抛出断网异常，但已交付 traceId 与 accepted
    vi.spyOn(assistantApi, 'streamAssistantChat').mockImplementation(async (_req, onEvent) => {
      onEvent({
        type: 'accepted',
        messageId: 'msg-rec-01',
        sessionId: 'sess-rec-01',
      })
      onEvent({
        type: 'status',
        status: 'GENERATING',
        traceId: 'tr-rec-999',
        eventId: 'evt-001',
      })
      onEvent({
        type: 'token',
        delta: '前半句内容',
        eventId: 'evt-002',
      })
      // 模拟断流
      throw new Error('Network dropped unexpectedly')
    })

    const replaySpy = vi.spyOn(assistantApi, 'replayAssistantStream').mockImplementation(
      async (traceId, lastEventId, onEvent) => {
        expect(traceId).toBe('tr-rec-999')
        expect(lastEventId).toBe('evt-002')
        onEvent?.({
          type: 'token',
          delta: '，后半句通过重放续接。',
          eventId: 'evt-003',
        })
        onEvent?.({
          type: 'done',
          traceId,
          outcome: 'ANSWERED',
        })
      },
    )

    const chat = useAssistantChat()
    await chat.send('测试断线重连')

    expect(replaySpy).toHaveBeenCalledWith(
      'tr-rec-999',
      'evt-002',
      expect.any(Function),
      expect.anything(),
    )
    expect(chat.status.value).toBe('COMPLETED')
    const assistantMsg = chat.messages.value.find((m) => m.role === 'assistant')
    expect(assistantMsg?.text).toBe('前半句内容，后半句通过重放续接。')
  })
})
