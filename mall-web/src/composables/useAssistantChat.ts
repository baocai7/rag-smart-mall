import { computed, ref, type Ref } from 'vue'
import {
  replayAssistantStream,
  streamAssistantChat,
  submitAssistantFeedback,
} from '@/api/domains/assistant/assistant.api'
import {
  isProductStockQuestion,
  resolveProductStockFact,
} from '@/api/domains/catalog/product-stock-fact'
import {
  isOrderLogisticsQuestion,
  resolveOrderLogisticsFact,
} from '@/api/domains/order/order-logistics-fact'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import type {
  AssistantStatus,
  ChatMessage,
  Citation,
  ToolCall,
  ToolResult,
} from '@/types/assistant'

const TERMINAL: AssistantStatus[] = ['COMPLETED', 'DEGRADED', 'FAILED', 'CANCELLED']

/** 问答 UI 编排：管理消息占位、事实旁路、SSE 事件与一次重放；真实传输及本机历史持久化分别由其他模块负责。 */
export function useAssistantChat(opts?: {
  productId?: Ref<string | undefined>
  sessionId?: Ref<string | undefined>
}) {
  const auth = useAuthStore()
  const status = ref<AssistantStatus>('IDLE')
  const messages = ref<ChatMessage[]>([])
  const sessionId = opts?.sessionId ?? ref<string>()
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
        return traceId.value ? '网络波动 · 断线重连中' : '正在连接'
      case 'RETRIEVING':
        return '正在检索资料'
      case 'TOOL_CALLING':
        return `工具调用 · ${toolName.value || '查询中'}`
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
    messages.value = []
    sessionId.value = undefined
  }

  /** 恢复 UI 消息并关闭流式标记；只接收已有 sessionId，不在这里向服务端取历史或验证快照。 */
  function hydrate(next: ChatMessage[], nextSessionId?: string) {
    stop()
    status.value = 'IDLE'
    toolName.value = undefined
    errorMessage.value = undefined
    activeAssistantId = null
    messages.value = next.map((item) => ({ ...item, streaming: false }))
    if (nextSessionId) sessionId.value = nextSessionId
  }

  // 仅中止当前客户端任务并收起消息的流式态；并未发送服务端撤销请求。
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

    // 真实旁路事实问答：物流 → 订单详情；库存 → 商品详情 stockHint。均不宣称 MCP/RAG。
    const factKind =
      runtimeConfig.VITE_USE_REAL_ORDER_API && isOrderLogisticsQuestion(q)
        ? 'order'
        : runtimeConfig.VITE_USE_REAL_PRODUCT_API && isProductStockQuestion(q)
          ? 'stock'
          : null

    if (factKind) {
      const msg = messages.value.find((m) => m.id === assistantId)
      try {
        if (factKind === 'order' && !auth.isLoggedIn) {
          if (msg) {
            msg.text =
              '查询本人订单物流需要先登录。登录后可在助手或订单详情查看承运商、运单与可见节点。'
            msg.streaming = false
          }
          status.value = 'COMPLETED'
          return
        }
        status.value = 'TOOL_CALLING'
        toolName.value = factKind === 'order' ? 'get_order_detail' : 'get_product_stock_hint'
        const fact =
          factKind === 'order'
            ? await resolveOrderLogisticsFact(q, abort.signal)
            : await resolveProductStockFact(opts?.productId?.value, abort.signal)
        if (!msg) return
        if ('error' in fact) {
          msg.text = fact.error
          msg.streaming = false
          status.value = 'COMPLETED'
          return
        }
        msg.text = fact.text
        msg.toolResult = fact.toolResult
        msg.citations =
          factKind === 'order' && 'orderId' in fact
            ? [
                {
                  sourceFile: '订单详情 API',
                  page: `/orders/${fact.orderId}`,
                  score: 1,
                  snippet: `订单 ${fact.orderNo} 状态与 shipment 时间线`,
                },
              ]
            : 'productId' in fact
              ? [
                  {
                    sourceFile: '商品详情 API',
                    page: `/product/${fact.productId}`,
                    score: 1,
                    snippet: 'stockHint 展示库存提示',
                  },
                ]
              : []
        msg.streaming = false
        status.value = 'COMPLETED'
        return
      } catch (e) {
        if (abort.signal.aborted) {
          status.value = 'CANCELLED'
          if (msg) {
            msg.streaming = false
            if (!msg.text) msg.text = '（已停止生成）'
          }
          return
        }
        if (msg) {
          msg.streaming = false
          msg.text =
            e instanceof Error
              ? e.message
              : factKind === 'order'
                ? '查询订单物流失败'
                : '查询库存提示失败'
        }
        status.value = 'FAILED'
        errorMessage.value = msg?.text
        return
      } finally {
        abort = null
        activeAssistantId = null
      }
    }

    let lastEventId: string | undefined = undefined
    let currentTraceId: string | undefined = undefined
    let receivedTerminalEvent = false

    // accepted 可将临时消息 ID 替换为服务端 ID；记录最后 eventId 作重放断点，此处没有基于 ID 的去重集合。
    const handleEvent = (ev: import('@/types/assistant').AssistantSseEvent) => {
      if (ev.eventId) {
        lastEventId = ev.eventId
      }
      const phase = status.value as AssistantStatus
      // Ignore late events after hard stop.
      if (phase === 'CANCELLED' || phase === 'FAILED') return
      const msg = messages.value.find((m) => m.id === activeAssistantId || m.id === assistantId)
      if (!msg) return

      switch (ev.type) {
        case 'accepted':
          if (ev.sessionId) sessionId.value = ev.sessionId
          if (ev.messageId) {
            msg.id = ev.messageId
            activeAssistantId = ev.messageId
          }
          if (!TERMINAL.includes(phase)) status.value = 'RETRIEVING'
          break
        case 'status':
          if (TERMINAL.includes(phase)) return
          status.value = ev.status
          if (ev.toolName) toolName.value = ev.toolName
          if (ev.traceId) {
            currentTraceId = ev.traceId
            traceId.value = ev.traceId
          }
          break
        case 'citation':
          citations.push(ev.citation)
          msg.citations = [...citations]
          break
        case 'citations':
          citations.push(...ev.citations)
          msg.citations = [...citations]
          break
        // 工具结果可先标记降级，后续 token 仍可追加；错误终态与用户停止后的事件则被忽略。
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
          receivedTerminalEvent = true
          msg.refused = true
          msg.text = ev.reason
          msg.streaming = false
          break
        case 'done':
          receivedTerminalEvent = true
          msg.streaming = false
          msg.traceId = ev.traceId
          traceId.value = ev.traceId
          currentTraceId = ev.traceId
          if (ev.refused || ev.outcome === 'REFUSED') msg.refused = true
          if (ev.outcome === 'DEGRADED') {
            msg.degraded = true
            status.value = 'DEGRADED'
          } else if (phase !== 'DEGRADED') {
            status.value = 'COMPLETED'
          }
          break
        case 'error':
          receivedTerminalEvent = true
          msg.streaming = false
          msg.degraded = true
          msg.text = msg.text || ev.message
          msg.traceId = ev.traceId
          traceId.value = ev.traceId
          currentTraceId = ev.traceId
          errorMessage.value = ev.message
          status.value =
            ev.code === 'MODEL_UNAVAILABLE' || ev.code === 'RAG_DEPENDENCY_UNAVAILABLE'
              ? 'DEGRADED'
              : 'FAILED'
          break
      }
    }

    try {
      await streamAssistantChat(
        {
          message: q,
          productIds: opts?.productId?.value ? [opts.productId.value] : [],
          mode: 'auto',
          sessionId: sessionId.value,
        },
        handleEvent,
        abort.signal,
      )

      // 若流在没有收到终止事件（done/refused/error）的情况下断开且已获取 traceId，自动触发重放通道恢复
      if (!receivedTerminalEvent && currentTraceId && !abort?.signal.aborted) {
        try {
          status.value = 'CONNECTING'
          await replayAssistantStream(currentTraceId, lastEventId, handleEvent, abort?.signal)
        } catch {
          // 重放如果失败或窗口过期，不阻断后续状态收口
        }
      }

      if (status.value === 'CONNECTING' || status.value === 'RETRIEVING' || status.value === 'GENERATING') {
        // Stream ended without done
        const msg = messages.value.find((m) => m.id === assistantId)
        if (msg) msg.streaming = false
        if (!TERMINAL.includes(status.value)) status.value = 'COMPLETED'
      }
    } catch (e) {
      if (abort?.signal.aborted) {
        status.value = 'CANCELLED'
      } else if (!receivedTerminalEvent && currentTraceId) {
        // 网络中断时尝试一次重放重连
        try {
          status.value = 'CONNECTING'
          await replayAssistantStream(currentTraceId, lastEventId, handleEvent, abort?.signal)
          if (!TERMINAL.includes(status.value)) status.value = 'COMPLETED'
        } catch {
          status.value = 'FAILED'
          errorMessage.value = e instanceof Error ? e.message : '流式问答失败'
          const msg = messages.value.find((m) => m.id === assistantId)
          if (msg) {
            msg.streaming = false
            msg.text = msg.text || errorMessage.value
          }
        }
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

  /** 反馈先乐观更新本条消息，接口失败恢复此前评分与原因；异常继续交给页面处理。 */
  async function submitFeedback(
    messageId: string,
    rating: 1 | -1,
    reason?: string | null,
    comment?: string | null,
  ): Promise<void> {
    const msg = messages.value.find((m) => m.id === messageId)
    if (!msg) return
    const prevRating = msg.feedbackRating
    const prevReason = msg.feedbackReason
    const prevComment = msg.feedbackComment
    msg.feedbackSubmitting = true
    msg.feedbackRating = rating
    msg.feedbackReason = reason || undefined
    msg.feedbackComment = comment || undefined
    try {
      await submitAssistantFeedback({
        messageId,
        rating,
        reason: reason || null,
        comment: comment || null,
      })
    } catch (err) {
      msg.feedbackRating = prevRating
      msg.feedbackReason = prevReason
      msg.feedbackComment = prevComment
      throw err
    } finally {
      msg.feedbackSubmitting = false
    }
  }

  return {
    status,
    statusLabel,
    messages,
    sessionId,
    toolName,
    traceId,
    errorMessage,
    busy,
    send,
    stop,
    reset,
    hydrate,
    submitFeedback,
  }
}
