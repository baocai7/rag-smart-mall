import { computed, ref, type Ref } from 'vue'
import { streamAssistantChat } from '@/api/assistant'
import type {
  AssistantStatus,
  ChatMessage,
  Citation,
  ToolCall,
  ToolResult,
} from '@/types/assistant'

const TERMINAL: AssistantStatus[] = ['COMPLETED', 'DEGRADED', 'FAILED', 'CANCELLED']

export function useAssistantChat(opts?: {
  productId?: Ref<string | undefined>
  sessionId?: Ref<string | undefined>
}) {
  const status = ref<AssistantStatus>('IDLE')
  const messages = ref<ChatMessage[]>([
    {
      id: 'welcome',
      role: 'assistant',
      text: '我会先检索商品事实、说明书和售后政策，再给出可追溯的回答。没有依据时会明确拒答。',
      citations: [
        {
          sourceFile: '智能购物问答边界.md',
          page: '§1',
          score: 0.94,
          snippet: '回答范围与拒答规则',
        },
      ],
    },
  ])
  const toolName = ref<string>()
  const traceId = ref<string>()
  const errorMessage = ref<string>()
  let abort: AbortController | null = null
  let activeAssistantId: string | null = null

  const busy = computed(() =>
    ['CONNECTING', 'RETRIEVING', 'TOOL_CALLING', 'GENERATING'].includes(status.value),
  )

  const statusLabel = computed(() => {
    switch (status.value) {
      case 'CONNECTING':
        return '正在连接'
      case 'RETRIEVING':
        return '正在检索资料'
      case 'TOOL_CALLING':
        return `工具调用 · ${toolName.value || 'MCP'}`
      case 'GENERATING':
        return '正在生成回答'
      case 'DEGRADED':
        return '服务降级'
      case 'FAILED':
        return '生成失败'
      case 'CANCELLED':
        return '已停止'
      case 'COMPLETED':
        return '回答完成'
      default:
        return '就绪'
    }
  })

  function reset() {
    stop()
    status.value = 'IDLE'
    toolName.value = undefined
    traceId.value = undefined
    errorMessage.value = undefined
    activeAssistantId = null
    messages.value = [
      {
        id: 'welcome',
        role: 'assistant',
        text: '我会先检索商品事实、说明书和售后政策，再给出可追溯的回答。没有依据时会明确拒答。',
        citations: [
          {
            sourceFile: '智能购物问答边界.md',
            page: '§1',
            score: 0.94,
            snippet: '回答范围与拒答规则',
          },
        ],
      },
    ]
  }

  function stop() {
    if (abort) {
      abort.abort()
      abort = null
    }
    if (busy.value) {
      status.value = 'CANCELLED'
      if (activeAssistantId) {
        const msg = messages.value.find((m) => m.id === activeAssistantId)
        if (msg) {
          msg.streaming = false
          if (!msg.text) msg.text = '（已停止生成）'
        }
      }
    }
  }

  async function send(question: string) {
    const q = question.trim()
    if (!q || busy.value) return

    messages.value.push({
      id: `user-${Date.now()}`,
      role: 'user',
      text: q,
    })

    const assistantId = `assistant-${Date.now()}`
    activeAssistantId = assistantId
    messages.value.push({
      id: assistantId,
      role: 'assistant',
      text: '',
      citations: [],
      streaming: true,
    })

    status.value = 'CONNECTING'
    toolName.value = undefined
    errorMessage.value = undefined
    abort = new AbortController()

    const citations: Citation[] = []
    const toolCalls: ToolCall[] = []
    let toolResult: ToolResult | undefined

    try {
      await streamAssistantChat(
        {
          message: q,
          productIds: opts?.productId?.value ? [opts.productId.value] : [],
          mode: 'auto',
          sessionId: opts?.sessionId?.value,
        },
        (ev) => {
          const phase = status.value as AssistantStatus
          // Ignore late events after hard stop.
          if (phase === 'CANCELLED' || phase === 'FAILED') return
          const msg = messages.value.find((m) => m.id === assistantId)
          if (!msg) return

          switch (ev.type) {
            case 'accepted':
              if (!TERMINAL.includes(phase)) status.value = 'RETRIEVING'
              break
            case 'status':
              if (TERMINAL.includes(phase)) return
              status.value = ev.status
              if (ev.toolName) toolName.value = ev.toolName
              break
            case 'citation':
              citations.push(ev.citation)
              msg.citations = [...citations]
              break
            case 'citations':
              citations.push(...ev.citations)
              msg.citations = [...citations]
              break
            case 'tool_result':
              toolResult = ev.toolResult
              msg.toolResult = ev.toolResult
              if (ev.toolResult.degraded) {
                status.value = 'DEGRADED'
                msg.degraded = true
              }
              break
            case 'toolCalls':
              toolCalls.push(...ev.toolCalls)
              msg.toolCalls = [...toolCalls]
              break
            case 'token':
              if (TERMINAL.includes(phase) && phase !== 'DEGRADED') return
              if (phase !== 'GENERATING' && phase !== 'DEGRADED') {
                status.value = 'GENERATING'
              }
              msg.text += ev.delta
              break
            case 'refused':
              msg.refused = true
              msg.text = ev.reason
              msg.streaming = false
              break
            case 'done':
              msg.streaming = false
              msg.traceId = ev.traceId
              traceId.value = ev.traceId
              if (ev.refused || ev.outcome === 'REFUSED') msg.refused = true
              if (ev.outcome === 'DEGRADED') {
                msg.degraded = true
                status.value = 'DEGRADED'
              }
              if (ev.outcome === 'DEGRADED') {
                status.value = 'DEGRADED'
              } else if (phase !== 'DEGRADED') {
                status.value = 'COMPLETED'
              }
              break
            case 'error':
              msg.streaming = false
              msg.degraded = true
              msg.text = msg.text || ev.message
              msg.traceId = ev.traceId
              traceId.value = ev.traceId
              errorMessage.value = ev.message
              status.value = ev.code === 'MODEL_UNAVAILABLE' ? 'DEGRADED' : 'FAILED'
              break
          }
        },
        abort.signal,
      )

      if (status.value === 'CONNECTING' || status.value === 'RETRIEVING' || status.value === 'GENERATING') {
        // Stream ended without done
        const msg = messages.value.find((m) => m.id === assistantId)
        if (msg) msg.streaming = false
        if (!TERMINAL.includes(status.value)) status.value = 'COMPLETED'
      }
    } catch (e) {
      if (abort?.signal.aborted) {
        status.value = 'CANCELLED'
      } else {
        status.value = 'FAILED'
        errorMessage.value = e instanceof Error ? e.message : '流式问答失败'
        const msg = messages.value.find((m) => m.id === assistantId)
        if (msg) {
          msg.streaming = false
          msg.text = msg.text || errorMessage.value
        }
      }
    } finally {
      abort = null
      activeAssistantId = null
      void toolResult
    }
  }

  return {
    status,
    statusLabel,
    messages,
    toolName,
    traceId,
    errorMessage,
    busy,
    send,
    stop,
    reset,
  }
}
