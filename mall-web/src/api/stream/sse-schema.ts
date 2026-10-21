import { z } from 'zod'
import type { AssistantSseEvent, Citation, ToolCall, ToolResult } from '@/types/assistant'
import type { SseFrame } from './sse-parser'

const EnvelopeSchema = z.record(z.string(), z.unknown())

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
          citation: {
            ...(body as Citation),
            sourceFile: String(body.sourceFile ?? body.sourceId ?? '知识来源'),
            page: body.page == null ? undefined : String(body.page),
            snippet:
              body.snippet == null && body.quote == null
                ? undefined
                : String(body.snippet ?? body.quote),
          },
        }
      case 'citations':
        return {
          type: 'citations',
          citations: Array.isArray(body.items)
            ? body.items.map((item) => {
                const row = EnvelopeSchema.parse(item)
                return {
                  ...(row as Citation),
                  sourceFile: String(row.sourceFile ?? row.sourceId ?? '知识来源'),
                  page: row.page == null ? undefined : String(row.page),
                  snippet:
                    row.snippet == null && row.quote == null
                      ? undefined
                      : String(row.snippet ?? row.quote),
                }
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

export function frameToAssistantEvent(frame: SseFrame): AssistantSseEvent | null {
  const ev = parseRawEvent(frame)
  if (ev && frame.id) {
    ev.eventId = frame.id
  }
  return ev
}
