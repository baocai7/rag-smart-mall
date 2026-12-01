/** 合成助手 SSE 事件体：关键词分支生成固定回答、引用与工具卡片；即使文案写“实时/MCP”，这里也没有真实检索、模型或工具调用。 */
import type { AssistantChatRequest, Citation, ToolResult } from '@/types/assistant'

/** 将单条事件按 SSE 的 event/data 与空行结束格式序列化；数据统一为 JSON。 */
function sse(event: string, data: unknown): string {
  return `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`
}

/** 以正则匹配问题返回预设文案，商品 ID 只影响上下文提示，不查询商品事实。 */
function buildDemoAnswer(question: string, productId?: string) {
  const productHint = productId ? '结合当前商品上下文，' : ''
  if (/库存|现货|有货/.test(question)) {
    return `${productHint}当前可售库存由 MCP 实时查询返回（见下方工具结果）。展示价仍以下单页服务端重算为准。`
  }
  if (/订单|物流|到哪|售后单|包裹/.test(question)) {
    const orderNo = question.match(/ZG\d+|AS\d{8}-\d{4}/)?.[0] || 'ZG2026090100001'
    return `你的订单 ${orderNo} 当前状态：已发货。物流：顺丰 SF1024888666，09-01 18:40 到达武汉转运中心。数据来自订单系统实时查询（MCP 工具）。`
  }
  if (/保修|售后|退换|退货/.test(question)) {
    return `${productHint}根据售后政策与说明书：质保期内非人为损坏可申请换新或维修；签收 7 日内未激活可无理由退货（演示文案）。智听 Pro 支持 7 天无理由退货（激活后除外）、15 天质量问题换货、12 个月整机保修。`
  }
  if (/降噪|续航|连两台|多设备/.test(question)) {
    return `${productHint}智听 Pro 支持约 40dB 主动降噪、综合续航约 30 小时，并可在两台设备间快速切换。具体参数以说明书章节为准。`
  }
  return `${productHint}我已按商品属性与已入库资料完成检索。通勤场景建议优先看降噪深度和佩戴舒适度：智听 Pro（¥899）性价比高；静界 ANC（¥1099）更适合长时间佩戴。需要规格对比或售后说明可以继续追问。`
}

/** 按问题类型合成引用和固定分值，供引用 UI 演示；这些分值不是实际向量或关键词检索分数。 */
function citationsFor(question: string, productId?: string): Citation[] {
  if (/订单|物流|到哪|售后单|包裹/.test(question)) {
    return [
      {
        sourceFile: 'MCP:get_order_shipment',
        page: 'realtime',
        score: 0.99,
        snippet: '订单实时物流查询结果',
      },
    ]
  }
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
  return [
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
}

/** 返回固定库存字段与当前时间戳；时间戳仅是生成时间，不表示库存经过实时查询。 */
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

/** 从问题抽取订单号后套用固定物流数据；未验证订单归属或真实物流。 */
function orderTool(question: string): ToolResult {
  const orderNo = question.match(/ZG\d+|AS\d{8}-\d{4}/)?.[0] || 'ZG2026090100001'
  return {
    toolName: 'get_order_shipment',
    source: 'MCP · order-readonly',
    timestamp: new Date().toISOString(),
    fields: [
      { label: '订单', value: orderNo },
      { label: '状态', value: '已发货' },
      { label: '物流', value: '顺丰 SF1024888666' },
      { label: '轨迹', value: '到达武汉转运中心' },
    ],
  }
}

/** 兼容两种提问字段和商品上下文；依次合成 accepted/状态/引用/工具/token/结束事件，拒答和模型故障走独立分支。 */
export function buildMockSseBody(req: AssistantChatRequest): string {
  const sessionId = req.sessionId || `sess-${Date.now()}`
  const messageId = `msg-${Date.now()}`
  const traceId = `tr-ai-${Math.random().toString(36).slice(2, 10)}`
  const q = (req.message || req.question || '').trim()
  const productId = req.productId || (Array.isArray(req.productIds) ? String(req.productIds[0] || '') : undefined)

  const parts: string[] = []
  parts.push(sse('accepted', { messageId, sessionId }))

  if (/医疗|治病|诊断|股票|中奖|处方|脱发|神药/.test(q)) {
    parts.push(sse('status', { status: 'RETRIEVING' }))
    parts.push(
      sse('refused', {
        reason:
          '这个问题超出我的回答范围。我只能基于商品资料和售后政策回答购物相关问题；医疗、投资类建议请咨询专业人士。',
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
  const cits = citationsFor(q, productId)
  for (const item of cits) parts.push(sse('citation', item))

  if (/库存|现货|有货/.test(q)) {
    parts.push(sse('status', { status: 'TOOL_CALLING', toolName: 'get_sku_availability' }))
    parts.push(sse('tool_result', inventoryTool(productId)))
  } else if (/订单|物流|到哪|售后单|包裹/.test(q)) {
    parts.push(sse('status', { status: 'TOOL_CALLING', toolName: 'get_order_shipment' }))
    parts.push(sse('tool_result', orderTool(q)))
  }

  parts.push(sse('status', { status: 'GENERATING' }))
  const answer = buildDemoAnswer(q, productId)
  const chunks = answer.match(/.{1,8}/g) || [answer]
  for (const delta of chunks) parts.push(sse('token', { delta }))
  parts.push(sse('done', { traceId, refused: false }))
  return parts.join('')
}
