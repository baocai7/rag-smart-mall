import { runtimeConfig } from '@/app/runtime-config'
import { httpClient } from '@/api/http/client'
import { getSseStream, postSseStream } from '@/api/stream/sse-client'
import type {
  AssistantChatRequest,
  AssistantSseEvent,
  CreateRagSessionPayload,
  RagFeedbackDto,
  RagMessagePageDto,
  RagSessionDto,
  RagSessionPageDto,
  SubmitFeedbackPayload,
} from './assistant.types'

export async function streamAssistantChat(
  req: AssistantChatRequest,
  onEvent: (event: AssistantSseEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const rawProductId =
    req.productId || (req.productIds && req.productIds.length > 0 ? String(req.productIds[0]) : undefined)
  const validProductId = rawProductId && /^[1-9]\d{0,19}$/.test(rawProductId) ? rawProductId : undefined

  let activeSessionId = req.sessionId
  if (!activeSessionId) {
    const session = await createServerSession(
      {
        productId: validProductId ?? null,
      },
      signal,
    )
    activeSessionId = session.sessionId
  }

  const payload: Record<string, unknown> = {
    sessionId: activeSessionId,
    message: req.message || req.question || '',
  }
  if (validProductId) {
    payload.productId = validProductId
  }
  if (req.constraints) {
    payload.constraints = req.constraints
  }

  await postSseStream({
    url: `${runtimeConfig.VITE_API_BASE_URL}/assistant/chat/stream`,
    body: payload,
    onEvent,
    signal,
  })
}

/** Day 48 / Day 65: 通过 traceId 与 Last-Event-ID 重放中断的 SSE 助理会话流 */
export async function replayAssistantStream(
  traceId: string,
  lastEventId?: string,
  onEvent?: (event: AssistantSseEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const headers: Record<string, string> = {}
  if (lastEventId) {
    headers['Last-Event-ID'] = lastEventId
  }
  await getSseStream({
    url: `${runtimeConfig.VITE_API_BASE_URL}/assistant/chat/stream/${encodeURIComponent(traceId)}/replay`,
    headers,
    onEvent: onEvent || (() => {}),
    signal,
  })
}

/** Day 48 / Day 65: 服务端会话列表（按 JWT 或 HttpOnly 游客 owner cookie 隔离） */
export async function listServerSessions(limit = 20, signal?: AbortSignal): Promise<RagSessionPageDto> {
  return httpClient.get<RagSessionPageDto, RagSessionPageDto>('/assistant/sessions', {
    params: { limit },
    signal,
  })
}

/** Day 48 / Day 65: 创建服务端会话 */
export async function createServerSession(
  payload?: CreateRagSessionPayload,
  signal?: AbortSignal,
): Promise<RagSessionDto> {
  return httpClient.post<RagSessionDto, RagSessionDto>(
    '/assistant/sessions',
    {
      productId: payload?.productId || null,
      title: payload?.title || null,
    },
    { signal },
  )
}

/** Day 48 / Day 65: 获取会话消息列表 */
export async function listServerSessionMessages(
  sessionId: string,
  limit = 50,
  signal?: AbortSignal,
): Promise<RagMessagePageDto> {
  return httpClient.get<RagMessagePageDto, RagMessagePageDto>(
    `/assistant/sessions/${encodeURIComponent(sessionId)}/messages`,
    {
      params: { limit },
      signal,
    },
  )
}

/** Day 48 / Day 65: 软删除服务端会话 */
export async function deleteServerSession(sessionId: string): Promise<void> {
  await httpClient.delete<void, void>(`/assistant/sessions/${encodeURIComponent(sessionId)}`)
}

/** Day 48 / Day 65: 登录后认领/绑定游客会话到当前账号（需持有有效游客 cookie） */
export async function claimServerSession(sessionId: string): Promise<void> {
  await httpClient.post<void, void>(
    `/assistant/sessions/${encodeURIComponent(sessionId)}/claim`,
    {},
  )
}

/** Day 48 / Day 65: 提交助手回答点赞/点踩质量反馈 */
export async function submitAssistantFeedback(
  payload: SubmitFeedbackPayload,
  signal?: AbortSignal,
): Promise<RagFeedbackDto> {
  return httpClient.post<RagFeedbackDto, RagFeedbackDto>(
    '/assistant/feedback',
    payload,
    { signal },
  )
}
