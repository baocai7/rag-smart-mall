import { describe, expect, it } from 'vitest'
import { CancelRegistry } from '@/api/http/cancel-registry'

describe('CancelRegistry', () => {
  it('aborts the previous controller when replacing the same key', () => {
    const registry = new CancelRegistry()
    const first = registry.replace('search')
    const second = registry.replace('search')
    expect(first.signal.aborted).toBe(true)
    expect(second.signal.aborted).toBe(false)
    registry.release('search', second)
    registry.abort('search')
    expect(second.signal.aborted).toBe(false)
  })
})
