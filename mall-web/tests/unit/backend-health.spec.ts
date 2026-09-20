import { describe, expect, it, vi, afterEach } from 'vitest'
import { fetchBackendHealth } from '@/api/http/backend-health'

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('fetchBackendHealth', () => {
  it('reports UP from actuator', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ status: 'UP' }), { status: 200 })),
    )
    const result = await fetchBackendHealth()
    expect(result.reachable).toBe(true)
    expect(result.status).toBe('UP')
    expect(result.message).toContain('8080')
  })

  it('reports unreachable when the app is down', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => {
        throw new TypeError('Failed to fetch')
      }),
    )
    const result = await fetchBackendHealth()
    expect(result.reachable).toBe(false)
  })
})
