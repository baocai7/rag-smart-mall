import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  applyDeregistration,
  cancelDeregistration,
  downloadUserDataExport,
  getDeregistrationState,
  readPrivacyPrefs,
  writePrivacyPrefs,
} from '@/utils/privacy'

afterEach(() => {
  localStorage.clear()
  vi.restoreAllMocks()
})

describe('Privacy Data & Deregistration Contracts (privacy.html)', () => {
  it('initializes default privacy preferences', () => {
    const prefs = readPrivacyPrefs('test-user-1')
    expect(prefs.loginProtect).toBe(true)
    expect(prefs.rememberGuide).toBe(true)
  })

  it('persists preferences per user', () => {
    writePrivacyPrefs({ loginProtect: false, rememberGuide: false }, 'user-a')
    expect(readPrivacyPrefs('user-a')).toEqual({ loginProtect: false, rememberGuide: false })
    expect(readPrivacyPrefs('user-b')).toEqual({ loginProtect: true, rememberGuide: true })
  })

  it('manages 7-day account deregistration cooling-off lifecycle', () => {
    const initial = getDeregistrationState('user-dereg-1')
    expect(initial.active).toBe(false)
    expect(initial.cooldownUntil).toBeNull()

    // Apply deregistration with 7-day cooldown
    const state = applyDeregistration('user-dereg-1', 7)
    expect(state.active).toBe(true)
    expect(state.appliedAt).toBeDefined()
    expect(state.cooldownUntil).toMatch(/^\d{4}-\d{2}-\d{2}$/)

    // State is retrievable from localStorage
    const saved = getDeregistrationState('user-dereg-1')
    expect(saved.active).toBe(true)
    expect(saved.cooldownUntil).toBe(state.cooldownUntil)

    // User can cancel during cooling-off period
    cancelDeregistration('user-dereg-1')
    const cancelled = getDeregistrationState('user-dereg-1')
    expect(cancelled.active).toBe(false)
    expect(cancelled.cooldownUntil).toBeNull()
  })

  it('generates downloadable JSON export file without memory leaks', () => {
    const mockCreateObjectURL = vi.fn().mockReturnValue('blob:mock-url')
    const mockRevokeObjectURL = vi.fn()
    window.URL.createObjectURL = mockCreateObjectURL
    window.URL.revokeObjectURL = mockRevokeObjectURL

    const clickSpy = vi.fn()
    const appendSpy = vi.spyOn(document.body, 'appendChild')
    const removeSpy = vi.spyOn(document.body, 'removeChild')

    // Mock HTMLAnchorElement click
    vi.spyOn(document, 'createElement').mockImplementation((tagName: string) => {
      const el = document.createElementNS('http://www.w3.org/1999/xhtml', tagName)
      if (tagName === 'a') {
        el.click = clickSpy
      }
      return el
    })

    const sampleData = {
      system: '智购 AI 商城',
      profile: { nickname: '张同学', mobileMasked: '138****0001' },
      sessionsCount: 3,
    }

    downloadUserDataExport(sampleData, 'test-export.json')

    expect(mockCreateObjectURL).toHaveBeenCalled()
    expect(clickSpy).toHaveBeenCalled()
    expect(appendSpy).toHaveBeenCalled()
    expect(removeSpy).toHaveBeenCalled()
    expect(mockRevokeObjectURL).toHaveBeenCalledWith('blob:mock-url')
  })
})
