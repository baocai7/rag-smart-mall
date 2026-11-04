export type { AssistantChatRequest, AssistantSseEvent, AssistantStatus } from '@/types/assistant'

export type RagSessionDto = {
  sessionId: string
  title?: string | null
  status: 'ACTIVE' | 'CLOSED' | 'DELETED'
  productId?: string | null
  createdAt: string
  expiresAt?: string | null
}

export type RagSessionPageDto = {
  items: RagSessionDto[]
  hasMore: boolean
}

export type RagMessageCitationDto = {
  ordinal: number
  sourceTitle: string
  sourceVersion?: number | null
  pageNo?: number | null
  quote?: string | null
  productId?: string | null
}

export type RagMessageSenderType = 'USER' | 'ASSISTANT' | 'AGENT' | 'SYSTEM'
export type RagMessageStatus = 'PENDING' | 'STREAMING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'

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

export type RagMessageDto = {
  messageId: string
  senderType: RagMessageSenderType
  content: string
  status: RagMessageStatus
  sequenceNo: number
  createdAt: string
  citations: RagMessageCitationDto[]
} & RagMessageGuideProjection

export type RagMessagePageDto = {
  items: RagMessageDto[]
  hasMore: boolean
}

export type CreateRagSessionPayload = {
  productId?: string | null
  title?: string | null
}

export type RagFeedbackReason =
  | 'NOT_RELEVANT'
  | 'FACTUAL_ERROR'
  | 'OUTDATED'
  | 'TOOL_ERROR'
  | 'UNSAFE'
  | 'OTHER'

export type SubmitFeedbackPayload = {
  messageId: string
  rating: 1 | -1
  reason?: RagFeedbackReason | string | null
  comment?: string | null
}

export type RagFeedbackDto = {
  feedbackId: string
  messageId: string
  rating: number
  reason: string | null
  comment: string | null
  createdAt: string
}
