import { z } from 'zod'
import type { AssistantSseEvent, Citation, ToolCall, ToolResult } from '@/types/assistant'
import type { SseFrame } from './sse-parser'

const EnvelopeSchema = z.record(z.string(), z.unknown())

/** 兼容历史与流式引用字段别名；版本只接受正安全整数，来源名称默认值仅供展示。 */
function citationFrom(row: Record<string, unknown>): Citation {
  const version = row.sourceVersion ?? row.version
  const page = row.pageNo ?? row.page
  return {
    ...(row as Citation),
    sourceFile: String(row.sourceTitle ?? row.sourceFile ?? row.sourceId ?? '知识来源'),
    version: typeof version === 'number' && Number.isSafeInteger(version) && version > 0 ? version : undefined,
    page: page == null ? undefined : String(page),
    snippet: row.snippet == null && row.quote == null ? undefined : String(row.snippet ?? row.quote),
  }
}

/** 容忍平铺或 data 嵌套载荷；Zod 只验证对象外壳，未知事件及解析失败被忽略，并非完整字段契约校验。 */
function parseRawEvent(frame: SseFrame): AssistantSseEvent | null {
  try {
    const raw = frame.data ? JSON.parse(frame.data) : {}
    const payload = EnvelopeSchema.parse(raw)
    const eventType = String(payload.type || frame.event)
    const nested = payload.data
    const body =
      nested && typeof nested === 'object' ? EnvelopeSchema.parse(nested) : payload

    switch (eventType) {
      case 'accepted':
        return {
          type: 'accepted',
          messageId: String(payload.messageId || ''),
          sessionId: String(payload.sessionId || ''),
        }
      case 'status':
        return {
          type: 'status',
          status: String(body.status || body.stage) as import('@/types/assistant').AssistantStatus,
          toolName: body.toolName ? String(body.toolName) : undefined,
          traceId: body.traceId ? String(body.traceId) : undefined,
        }
      case 'token':
        return { type: 'token', delta: String(body.delta ?? body.text ?? '') }
      case 'citation':
        return {
          type: 'citation',
          citation: citationFrom(body),
        }
      case 'citations':
        return {
          type: 'citations',
          citations: Array.isArray(body.items)
            ? body.items.map((item) => {
                return citationFrom(EnvelopeSchema.parse(item))
              })
            : [],
        }
      case 'toolCalls':
        return {
          type: 'toolCalls',
          toolCalls: Array.isArray(body.items) ? (body.items as ToolCall[]) : [],
        }
      case 'tool_result':
        return { type: 'tool_result', toolResult: payload as unknown as ToolResult }
      case 'refused':
        return { type: 'refused', reason: String(payload.reason || '') }
      case 'done':
        return {
          type: 'done',
          traceId: String(body.traceId || ''),
          outcome: body.outcome as 'ANSWERED' | 'REFUSED' | 'DEGRADED' | undefined,
          refused: Boolean(body.refused || body.outcome === 'REFUSED'),
        }
      case 'error':
        return {
          type: 'error',
          code: String(payload.code || 'SSE_ERROR'),
          message: String(payload.message || '流式问答失败'),
          traceId: payload.traceId ? String(payload.traceId) : undefined,
        }
      default:
        return null
    }
  } catch {
    return null
  }
}

/** 将协议 id 附到业务事件，供上层记录重放断点；此处不执行事件去重。 */
export function frameToAssistantEvent(frame: SseFrame): AssistantSseEvent | null {
  const ev = parseRawEvent(frame)
  if (ev && frame.id) {
    ev.eventId = frame.id
  }
  return ev
}
