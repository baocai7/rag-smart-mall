import type { RagMessageDto, RagMessagePageDto, RagSessionDto } from '@/api/domains/assistant/assistant.types'

/** Compile-only public-wire boundaries. This file is checked by tsconfig.rag-contract.json. */
export function checkRagHistoryTypes(message: RagMessageDto, page: RagMessagePageDto) {
  const sender: 'USER' | 'ASSISTANT' | 'AGENT' | 'SYSTEM' = message.senderType
  const sequence: number = message.sequenceNo
  const citations = page.items.flatMap((item) => item.citations)
  // @ts-expect-error The Java DTO exposes senderType, not a client role alias.
  const oldRole = message.role
  // @ts-expect-error The Java DTO exposes sequenceNo, not a client seq alias.
  const oldSequence = message.seq
  if (message.guidePlanState === 'AVAILABLE') {
    const historical: true = message.guidePlanHistorical
    const plan: Readonly<Record<string, unknown>> = message.guidePlan
    return { sender, sequence, citations, historical, plan, oldRole, oldSequence }
  }
  // @ts-expect-error An unavailable/absent plan cannot be consumed as an available object.
  const plan: Readonly<Record<string, unknown>> = message.guidePlan
  return { sender, sequence, citations, plan, oldRole, oldSequence }
}

// Java omits nullable session fields under the current NON_NULL serialization policy.
export const nullableSession = {
  sessionId: '01K00000000000000000000000', status: 'ACTIVE', createdAt: '2026-10-30T00:00:00',
} satisfies RagSessionDto
