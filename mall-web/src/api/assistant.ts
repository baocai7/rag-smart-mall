import type { AssistantChatRequest, Citation, ToolResult } from '@/types/assistant'
import { createSseParser, frameToAssistantEvent } from '@/utils/sseParse'
import type { AssistantSseEvent } from '@/types/assistant'

function sse(event: string, data: unknown): string {
  return `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`
}

function buildDemoAnswer(question: string, productId?: string) {
  const productHint = productId ? '结合当前商品上下文，' : ''
  if (/库存|现货|有货/.test(question)) {
    return `${productHint}当前可售库存由 MCP 实时查询返回（见下方工具结果）。展示价仍以下单页服务端重算为准。`
  }
  if (/保修|售后|退换/.test(question)) {
    return `${productHint}根据售后政策与说明书：质保期内非人为损坏可申请换新或维修；签收 7 日内未激活可无理由退货（演示文案）。`
  }
  if (/降噪|续航|连两台|多设备/.test(question)) {
    return `${productHint}智听 Pro 支持约 40dB 主动降噪、综合续航约 30 小时，并可在两台设备间快速切换。具体参数以说明书章节为准。`
  }
  return `${productHint}我已按商品属性与已入库资料完成检索。建议关注颜色/套装与库存提示；需要规格对比或售后说明可以继续追问。`
}

function citationsFor(question: string, productId?: string): Citation[] {
  const base: Citation[] = [
    {
      sourceFile: '智听 Pro 产品说明书.pdf',
      page: '2.1–2.4',
      productId: productId || 'p-1001',
      score: 0.96,
      snippet: '主动降噪与多设备切换说明',
    },
    {
      sourceFile: '平台售后政策.docx',
      page: '§3',
      score: 0.91,
      snippet: '7 日无理由与质保边界',
    },
  ]
  if (/库存|现货|有货/.test(question)) {
    return [
      {
        sourceFile: 'MCP:get_sku_availability',
        page: 'realtime',
        productId: productId || 'p-1001',
        score: 0.99,
        snippet: '实时库存查询结果',
      },
    ]
  }
  return base
}

function inventoryTool(productId?: string): ToolResult {
  return {
    toolName: 'get_sku_availability',
    source: 'MCP · inventory-readonly',
    timestamp: new Date().toISOString(),
    fields: [
      { label: 'SKU', value: 'sku-zt-pro-black' },
      { label: '商品', value: productId || 'p-1001' },
      { label: '可售', value: '36' },
      { label: '预占', value: '4' },
      { label: '仓库', value: '华东一仓' },
    ],
  }
}

/** Build a demo SSE body (may intentionally split frames across chunks). */
export function buildMockSseBody(req: AssistantChatRequest): string {
  const sessionId = req.sessionId || `sess-${Date.now()}`
  const messageId = `msg-${Date.now()}`
  const traceId = `tr-ai-${Math.random().toString(36).slice(2, 10)}`
  const q = (req.message || req.question || '').trim()

  const parts: string[] = []
  parts.push(sse('accepted', { messageId, sessionId }))

  if (/医疗|治病|诊断|股票|中奖|处方/.test(q)) {
    parts.push(sse('status', { status: 'RETRIEVING' }))
    parts.push(
      sse('refused', {
        reason:
          '这类问题不在当前商品知识库与服务边界内，我不能基于不足的依据给出结论。你可以询问商品功能、说明书、售后或订单信息。',
      }),
    )
    parts.push(sse('done', { traceId, refused: true }))
    return parts.join('')
  }

  if (/模型故障|503|模型 api|model api/.test(q.toLowerCase())) {
    parts.push(sse('status', { status: 'RETRIEVING' }))
    parts.push(
      sse('error', {
        code: 'MODEL_UNAVAILABLE',
        message: '生成模型暂不可用（演示 DEGRADED）。请稍后重试。',
        traceId,
      }),
    )
    return parts.join('')
  }

  parts.push(sse('status', { status: 'RETRIEVING' }))

  const cits = citationsFor(q, req.productId)
  for (const c of cits) {
    parts.push(sse('citation', c))
  }

  if (/库存|现货|有货/.test(q)) {
    parts.push(sse('status', { status: 'TOOL_CALLING', toolName: 'get_sku_availability' }))
    parts.push(sse('tool_result', inventoryTool(req.productId)))
  }

  parts.push(sse('status', { status: 'GENERATING' }))
  const answer = buildDemoAnswer(q, req.productId)
  // Emit tokens in small pieces to exercise the parser
  const chunks = answer.match(/.{1,8}/g) || [answer]
  for (const delta of chunks) {
    parts.push(sse('token', { delta }))
  }
  parts.push(sse('done', { traceId, refused: false }))
  return parts.join('')
}

export async function streamAssistantChat(
  req: AssistantChatRequest,
  onEvent: (event: AssistantSseEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  // Prefer real endpoint when configured; fall back to local mock stream.
  const useMock = import.meta.env.VITE_ASSISTANT_MOCK !== '0'

  if (!useMock) {
    const res = await fetch(`${import.meta.env.VITE_API_BASE_URL || '/api/v1'}/assistant/chat/stream`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({
        sessionId: req.sessionId ?? null,
        message: req.message || req.question || '',
        productIds: req.productIds || (req.productId ? [req.productId] : []),
        mode: req.mode || 'auto',
      }),
      signal,
    })
    if (!res.ok || !res.body) {
      throw new Error(`SSE 连接失败 (${res.status})`)
    }
    await consumeSseStream(res.body, onEvent, signal)
    return
  }

  const body = buildMockSseBody(req)
  // Intentionally split mid-frame to verify buffer logic
  const mid = Math.floor(body.length / 2)
  const stream = new ReadableStream<Uint8Array>({
    async start(controller) {
      const enc = new TextEncoder()
      if (signal?.aborted) {
        controller.close()
        return
      }
      controller.enqueue(enc.encode(body.slice(0, mid)))
      await delay(90, signal)
      if (signal?.aborted) {
        controller.close()
        return
      }
      // Emit remaining in paced slices
      const rest = body.slice(mid)
      const slice = 48
      for (let i = 0; i < rest.length; i += slice) {
        if (signal?.aborted) break
        controller.enqueue(enc.encode(rest.slice(i, i + slice)))
        await delay(28, signal)
      }
      controller.close()
    },
  })

  await consumeSseStream(stream, onEvent, signal)
}

async function consumeSseStream(
  body: ReadableStream<Uint8Array>,
  onEvent: (event: AssistantSseEvent) => void,
  signal?: AbortSignal,
) {
  const reader = body.getReader()
  const decoder = new TextDecoder('utf-8')
  const parser = createSseParser()

  try {
    while (true) {
      if (signal?.aborted) break
      const { done, value } = await reader.read()
      if (done) break
      const text = decoder.decode(value, { stream: true })
      for (const frame of parser.push(text)) {
        const ev = frameToAssistantEvent(frame)
        if (ev) onEvent(ev)
      }
    }
    for (const frame of parser.flush()) {
      const ev = frameToAssistantEvent(frame)
      if (ev) onEvent(ev)
    }
  } finally {
    reader.releaseLock()
  }
}

function delay(ms: number, signal?: AbortSignal) {
  return new Promise<void>((resolve) => {
    if (signal?.aborted) {
      resolve()
      return
    }
    const t = window.setTimeout(() => resolve(), ms)
    signal?.addEventListener(
      'abort',
      () => {
        window.clearTimeout(t)
        resolve()
      },
      { once: true },
    )
  })
}
