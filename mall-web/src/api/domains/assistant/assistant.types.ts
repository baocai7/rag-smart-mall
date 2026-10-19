export type { AssistantChatRequest, AssistantSseEvent, AssistantStatus } from '@/types/assistant'

export type RagSessionDto = {
  sessionId: string
  title: string | null
  status: string
  productId: string | null
  createdAt: string
  expiresAt: string | null
}

export type RagSessionPageDto = {
  items: RagSessionDto[]
  hasMore: boolean
}

export type RagMessageDto = {
  messageId: string
  role: 'USER' | 'ASSISTANT' | string
  content: string
  status: string
  seq: number
  createdAt: string
}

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
