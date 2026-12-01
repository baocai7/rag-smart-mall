/**
 * @module api/domains/assistant/assistant.api
 * 智能导购助手领域 API，封装 SSE 流式对话、断流重放、服务端会话管理、游客会话认领及质量反馈提交接口。
 */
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

/**
 * 发起智能导购助手 SSE 流式对话请求。
 * 若请求未携带 `sessionId`，会先自动调用 `createServerSession` 创建新会话，再通过 POST SSE 接收流式事件。
 *
 * @param req 对话请求参数（包含问题文本、可选会话 ID、关联商品 ID 与约束条件）
 * @param onEvent 每次收到后端推送的 SSE 事件时的回调函数
 * @param signal 可选取消信号，用于中断流式生成
 * @returns 流式对话结束后的 Promise
 */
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

/**
 * Day 48 / Day 65: 通过 traceId 与 Last-Event-ID 重放中断的 SSE 助理会话流。
 *
 * @param traceId 对应对话流的链路追踪 ID
 * @param lastEventId 客户端已接收的最后一条事件 ID，用于断点续传
 * @param onEvent 重放过程中收到 SSE 事件时的回调函数
 * @param signal 可选取消信号
 * @returns 流式重放结束后的 Promise
 */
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

/**
 * Day 48 / Day 65: 服务端会话列表（按 JWT 或 HttpOnly 游客 owner cookie 隔离）。
 *
 * @param limit 单页返回的最大会话数量，默认 20
 * @param signal 可选请求取消信号
 * @returns 会话分页结果 Promise
 */
export async function listServerSessions(limit = 20, signal?: AbortSignal): Promise<RagSessionPageDto> {
  return httpClient.get<RagSessionPageDto, RagSessionPageDto>('/assistant/sessions', {
    params: { limit },
    signal,
  })
}

/**
 * Day 48 / Day 65: 创建服务端会话。
 *
 * @param payload 会话创建参数（可选关联商品 ID 与初始标题）
 * @param signal 可选请求取消信号
 * @returns 新创建的服务端会话信息 Promise
 */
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

/**
 * Day 48 / Day 65: 获取会话消息列表。
 *
 * @param sessionId 目标会话 ID
 * @param limit 单页返回的最大消息数量，默认 50
 * @param signal 可选请求取消信号
 * @returns 会话历史消息分页结果 Promise
 */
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

/**
 * Day 48 / Day 65: 软删除服务端会话。
 *
 * @param sessionId 目标会话 ID
 * @returns 无返回值 Promise
 */
export async function deleteServerSession(sessionId: string): Promise<void> {
  await httpClient.delete<void, void>(`/assistant/sessions/${encodeURIComponent(sessionId)}`)
}

/**
 * Day 48 / Day 65: 登录后认领/绑定游客会话到当前账号（需持有有效游客 cookie）。
 *
 * @param sessionId 待认领的游客会话 ID
 * @returns 无返回值 Promise
 */
export async function claimServerSession(sessionId: string): Promise<void> {
  await httpClient.post<void, void>(
    `/assistant/sessions/${encodeURIComponent(sessionId)}/claim`,
    {},
  )
}

/**
 * Day 48 / Day 65: 提交助手回答点赞/点踩质量反馈。
 *
 * @param payload 反馈提交内容（消息 ID、评分、原因分类与补充说明）
 * @param signal 可选请求取消信号
 * @returns 持久化后的反馈记录 Promise
 */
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
