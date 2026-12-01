/**
 * @module api/domains/assistant/assistant.types
 * 智能导购助手领域 DTO 与请求/响应类型定义。
 */
export type { AssistantChatRequest, AssistantSseEvent, AssistantStatus } from '@/types/assistant'

/** RAG 导购会话摘要 DTO */
export type RagSessionDto = {
  /** 会话唯一 ID */
  sessionId: string
  /** 会话标题（首轮提问后可能自动生成） */
  title?: string | null
  /** 会话生命周期状态 */
  status: 'ACTIVE' | 'CLOSED' | 'DELETED'
  /** 关联商品 ID（如有） */
  productId?: string | null
  /** 创建时间 ISO 字符串 */
  createdAt: string
  /** 过期时间 ISO 字符串 */
  expiresAt?: string | null
}

/** RAG 会话列表分页结果 DTO */
export type RagSessionPageDto = {
  items: RagSessionDto[]
  hasMore: boolean
}

/** 助手回答引用来源（Citation）DTO */
export type RagMessageCitationDto = {
  /** 引用序号 */
  ordinal: number
  /** 来源文档标题 */
  sourceTitle: string
  /** 来源文档版本号 */
  sourceVersion?: number | null
  /** 来源页码 */
  pageNo?: number | null
  /** 摘录原文片段 */
  quote?: string | null
  /** 关联商品 ID */
  productId?: string | null
}

/** 会话消息发送方角色类型 */
export type RagMessageSenderType = 'USER' | 'ASSISTANT' | 'AGENT' | 'SYSTEM'

/** 会话消息生成状态 */
export type RagMessageStatus = 'PENDING' | 'STREAMING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'

/** 历史消息中附带的导购方案投影联合类型 */
type RagMessageGuideProjection =
  | {
      guidePlanState: 'AVAILABLE'
      /** Public historical projection; consumers must narrow it before interpreting plan-specific fields. */
      guidePlan: Readonly<Record<string, unknown>>
      guidePlanHistorical: true
    }
  | {
      guidePlanState: 'NONE' | 'UNAVAILABLE'
      guidePlan?: null
      guidePlanHistorical?: null
    }

/** 单条 RAG 会话消息 DTO */
export type RagMessageDto = {
  messageId: string
  senderType: RagMessageSenderType
  content: string
  status: RagMessageStatus
  sequenceNo: number
  createdAt: string
  citations: RagMessageCitationDto[]
} & RagMessageGuideProjection

/** 会话消息分页结果 DTO */
export type RagMessagePageDto = {
  items: RagMessageDto[]
  hasMore: boolean
}

/** 创建服务端会话请求参数 */
export type CreateRagSessionPayload = {
  productId?: string | null
  title?: string | null
}

/** 助手回答质量负反馈原因枚举 */
export type RagFeedbackReason =
  | 'NOT_RELEVANT'
  | 'FACTUAL_ERROR'
  | 'OUTDATED'
  | 'TOOL_ERROR'
  | 'UNSAFE'
  | 'OTHER'

/** 提交助手回答质量反馈请求体 */
export type SubmitFeedbackPayload = {
  /** 目标助手消息 ID */
  messageId: string
  /** 评价分值：1 表示点赞，-1 表示点踩 */
  rating: 1 | -1
  /** 负反馈原因编码 */
  reason?: RagFeedbackReason | string | null
  /** 补充文字说明 */
  comment?: string | null
}

/** 质量反馈提交成功返回的 DTO */
export type RagFeedbackDto = {
  feedbackId: string
  messageId: string
  rating: number
  reason: string | null
  comment: string | null
  createdAt: string
}
