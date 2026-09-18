export type SseFrame = {
  event: string
  data: string
  id?: string
}

/** Incremental SSE parser: buffers across chunk boundaries (UTF-8 safe at string level). */
export function createSseParser() {
  let buffer = ''

  function consumeBlock(block: string): SseFrame | null {
    const lines = block.split(/\r?\n/)
    let event = 'message'
    let id: string | undefined
    const dataLines: string[] = []

    for (const line of lines) {
      if (!line || line.startsWith(':')) continue
      const colon = line.indexOf(':')
      const field = colon === -1 ? line : line.slice(0, colon)
      let value = colon === -1 ? '' : line.slice(colon + 1)
      if (value.startsWith(' ')) value = value.slice(1)

      if (field === 'event') event = value
      else if (field === 'data') dataLines.push(value)
      else if (field === 'id') id = value
    }

    if (!dataLines.length && event === 'message') return null
    return { event, data: dataLines.join('\n'), id }
  }

  return {
    push(chunk: string): SseFrame[] {
      buffer += chunk
      const frames: SseFrame[] = []
      // Normalize CRLF then split on blank line
      buffer = buffer.replace(/\r\n/g, '\n')
      let idx: number
      while ((idx = buffer.indexOf('\n\n')) !== -1) {
        const block = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        const frame = consumeBlock(block)
        if (frame) frames.push(frame)
      }
      return frames
    },
    flush(): SseFrame[] {
      if (!buffer.trim()) {
        buffer = ''
        return []
      }
      const frame = consumeBlock(buffer)
      buffer = ''
      return frame ? [frame] : []
    },
  }
}

export function frameToAssistantEvent(frame: SseFrame): import('@/types/assistant').AssistantSseEvent | null {
  try {
    const payload = frame.data ? JSON.parse(frame.data) : {}
    const eventType = payload.type || frame.event
    const body = payload.data && typeof payload.data === 'object' ? payload.data : payload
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
          status: body.status || body.stage,
          toolName: body.toolName,
          traceId: body.traceId,
        }
      case 'token':
        return { type: 'token', delta: String(body.delta ?? body.text ?? '') }
      case 'citation':
        return {
          type: 'citation',
          citation: {
            ...body,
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
            ? body.items.map((item: Record<string, unknown>) => ({
                ...item,
                sourceFile: String(item.sourceFile ?? item.sourceId ?? '知识来源'),
                page: item.page == null ? undefined : String(item.page),
                snippet:
                  item.snippet == null && item.quote == null
                    ? undefined
                    : String(item.snippet ?? item.quote),
              }))
            : [],
        }
      case 'toolCalls':
        return { type: 'toolCalls', toolCalls: Array.isArray(body.items) ? body.items : [] }
      case 'tool_result':
        return { type: 'tool_result', toolResult: payload }
      case 'refused':
        return { type: 'refused', reason: String(payload.reason || '') }
      case 'done':
        return {
          type: 'done',
          traceId: String(body.traceId || ''),
          outcome: body.outcome,
          refused: Boolean(body.refused || body.outcome === 'REFUSED'),
        }
      case 'error':
        return {
          type: 'error',
          code: String(payload.code || 'SSE_ERROR'),
          message: String(payload.message || '流式问答失败'),
          traceId: payload.traceId,
        }
      default:
        return null
    }
  } catch {
    return null
  }
}
