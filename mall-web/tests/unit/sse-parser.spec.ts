import { describe, expect, it } from 'vitest'
import { createSseParser } from '@/api/stream/sse-parser'
import { frameToAssistantEvent } from '@/api/stream/sse-schema'

describe('SSE parser', () => {
  it('reassembles frames split across chunks', () => {
    const parser = createSseParser()
    const first = parser.push('event: token\ndata: {"delta":"你')
    const second = parser.push('好"}\n\n')
    expect(first).toHaveLength(0)
    expect(second).toHaveLength(1)
    expect(frameToAssistantEvent(second[0]!)).toEqual({ type: 'token', delta: '你好' })
  })
})
