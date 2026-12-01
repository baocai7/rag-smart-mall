export type AssistantStatus =
  | 'IDLE'
  | 'CONNECTING'
  | 'RETRIEVING'
  | 'TOOL_CALLING'
  | 'GENERATING'
  | 'COMPLETED'
  | 'DEGRADED'
  | 'FAILED'
  | 'CANCELLED'

/** 引用既可指向知识快照也可指向事实 API；可选 score 的含义由来源决定，不统一解释为置信度。 */
export type Citation = {
  sourceFile: string
  sourceId?: string | number
  version?: number
  page?: string
  productId?: string
  score?: number
  snippet?: string
  quote?: string
}

export type ToolResultField = {
  label: string
  value: string
}

export type ToolResult = {
  toolName: string
  source: string
  timestamp: string
  fields: ToolResultField[]
  degraded?: boolean
}

export type ToolCall = {
  name: string
  status?: 'STARTED' | 'SUCCEEDED' | 'FAILED' | string
  result?: ToolResult
}

/** 页面消息模型包含流式与反馈交互标记，这些 UI 字段不等同于服务端消息持久化结构。 */
export type ChatMessage = {
  id: string
  role: 'user' | 'assistant'
  text: string
  citations?: Citation[]
  refused?: boolean
  toolResult?: ToolResult
  toolCalls?: ToolCall[]
  degraded?: boolean
  traceId?: string
  streaming?: boolean
  feedbackRating?: 1 | -1
  feedbackReason?: string
  feedbackComment?: string
  feedbackSubmitting?: boolean
}

/** 流式事件以 type 区分载荷；eventId 用作重放位置，类型定义不执行解析校验或去重。 */
export type AssistantSseEvent = (
  | { type: 'accepted'; messageId: string; sessionId: string }
  | { type: 'status'; status: AssistantStatus; toolName?: string; traceId?: string }
  | { type: 'token'; delta: string }
  | { type: 'citation'; citation: Citation }
  | { type: 'citations'; citations: Citation[] }
  | { type: 'toolCalls'; toolCalls: ToolCall[] }
  | { type: 'tool_result'; toolResult: ToolResult }
  | { type: 'refused'; reason: string }
  | { type: 'done'; traceId: string; outcome?: 'ANSWERED' | 'REFUSED' | 'DEGRADED'; refused?: boolean }
  | { type: 'error'; code: string; message: string; traceId?: string }
) & { eventId?: string }

export type AssistantChatRequest = {
  sessionId?: string | null
  message: string
  productIds?: Array<string | number>
  mode?: 'knowledge' | 'guide' | 'auto'
  constraints?: string
  /** @deprecated use message/productIds */
  question?: string
  /** @deprecated use productIds */
  productId?: string
}
