import { describe, expect, it } from 'vitest'
import { nextStatusFromEvent } from '@/api/stream/sse-state'

describe('SSE state machine', () => {
  it('ignores tokens after a hard terminal status', () => {
    expect(
      nextStatusFromEvent('FAILED', { type: 'token', delta: 'x' }),
    ).toBe('FAILED')
  })

  it('keeps degraded while generating remaining tokens', () => {
    expect(
      nextStatusFromEvent('DEGRADED', { type: 'token', delta: 'x' }),
    ).toBe('DEGRADED')
  })
})
