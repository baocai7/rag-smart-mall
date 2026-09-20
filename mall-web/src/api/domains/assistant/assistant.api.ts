import { runtimeConfig } from '@/app/runtime-config'
import { postSseStream } from '@/api/stream/sse-client'
import type { AssistantChatRequest, AssistantSseEvent } from './assistant.types'

export async function streamAssistantChat(
  req: AssistantChatRequest,
  onEvent: (event: AssistantSseEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  await postSseStream({
    url: `${runtimeConfig.VITE_API_BASE_URL}/assistant/chat/stream`,
    body: {
      sessionId: req.sessionId ?? null,
      message: req.message || req.question || '',
      productIds: req.productIds || (req.productId ? [req.productId] : []),
      mode: req.mode || 'auto',
    },
    onEvent,
    signal,
  })
}
