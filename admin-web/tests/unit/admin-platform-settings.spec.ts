import { beforeEach, describe, expect, it, vi } from 'vitest'
const http = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('@/api/apiClient', () => ({ default: http }))
import { PLATFORM_SETTINGS, adminPlatformSettingsApi, validateSetting } from '@/api/admin-platform-settings'
const entry = PLATFORM_SETTINGS.find(d => d.key === 'entries')!
const timeout = PLATFORM_SETTINGS.find(d => d.key === 'timeout')!
const rates = PLATFORM_SETTINGS.find(d => d.key === 'rates')!
beforeEach(() => vi.clearAllMocks())
describe('versioned platform setting contracts', () => {
  it('sends only exact backend keys with explicit confirmation and expected version', async () => {
    http.post.mockResolvedValue({ data: { version: 3, source: 'DATABASE_ACTIVE', flags: { aiChat: false, aiGuide: true, guestAiChat: false }, effectiveAt: '2026-11-04T00:00:00Z' } })
    await adminPlatformSettingsApi.publish(entry, 2, { aiChat: false, aiGuide: true, guestAiChat: false, recommendation: true })
    expect(http.post).toHaveBeenCalledWith('/admin/platform/assistant-entry-settings', { confirmed: true, expectedVersion: 2, aiChat: false, aiGuide: true, guestAiChat: false })
  })
  it('reads effective values and backend history without inventing versions', async () => {
    http.get.mockResolvedValue({ data: { effective: { version: 7, source: 'DATABASE_ACTIVE', requestTimeout: 'PT15S' }, history: [{ version: 7, status: 'ACTIVE', requestTimeout: 'PT15S' }] } })
    const read = await adminPlatformSettingsApi.read(timeout)
    expect(read.effective.version).toBe(7)
    expect(read.effective.values.requestTimeoutSeconds).toBe(15)
    expect(read.history[0]?.values.requestTimeoutSeconds).toBe(15)
  })
  it('preserves fractional deployment timeout as read-only current data', async () => {
    http.get.mockResolvedValue({ data: { effective: { version: 0, source: 'DEPLOYMENT_DEFAULT', requestTimeout: 'PT0.5S' }, history: [] } })
    expect((await adminPlatformSettingsApi.read(timeout)).effective.values.requestTimeoutSeconds).toBe(0.5)
    expect(validateSetting(timeout, { requestTimeoutSeconds: 0.5 })).toBeTruthy()
  })
  it.each([NaN, Infinity, 2, 61, 3.5, '', '15'])('rejects invalid timeout %s before HTTP', async value => {
    await expect(adminPlatformSettingsApi.publish(timeout, 0, { requestTimeoutSeconds: value })).rejects.toThrow()
    expect(http.post).not.toHaveBeenCalled()
  })
  it('checks the rate relationship', () => {
    expect(validateSetting(rates, { guestRequestsPerHour: 20, userRequestsPerHour: 20 })).toBeTruthy()
    expect(validateSetting(rates, { guestRequestsPerHour: 20, userRequestsPerHour: 21 })).toBeNull()
  })
  it('rejects an unavailable read without replacing it with demonstration defaults', async () => {
    http.get.mockRejectedValue(new Error('unavailable'))
    await expect(adminPlatformSettingsApi.read(entry)).rejects.toThrow('unavailable')
  })
  it('rejects malformed backend fields', async () => {
    http.get.mockResolvedValue({ data: { effective: { version: 1, source: 'DATABASE_ACTIVE', flags: { aiChat: 'false' } }, history: [] } })
    await expect(adminPlatformSettingsApi.read(entry)).rejects.toThrow()
  })
  it('accepts zero daily budget and bounded knowledge settings', () => {
    expect(validateSetting(PLATFORM_SETTINGS.find(d => d.key === 'budget')!, { chatCalls: 0, embeddingCalls: 0 })).toBeNull()
    const retrieval = PLATFORM_SETTINGS.find(d => d.key === 'retrieval')!
    expect(validateSetting(retrieval, { similarityThreshold: 0.123456, bm25TopK: 10, knnTopK: 1 })).toBeNull()
    expect(validateSetting(retrieval, { similarityThreshold: 0.1234567, bm25TopK: 10, knnTopK: 1 })).toBeTruthy()
  })
})
