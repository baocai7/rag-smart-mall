import { afterEach, describe, expect, it } from 'vitest'
import {
  clearGuideSessions,
  listAssistantSessions,
  sessionPreview,
  upsertAssistantSession,
} from '@/utils/assistant-sessions'
import { isGuideMemoryEnabled, readPrivacyPrefs, writePrivacyPrefs } from '@/utils/privacy'

afterEach(() => {
  localStorage.clear()
})

describe('privacy prefs', () => {
  it('defaults to login protect and guide memory on', () => {
    expect(readPrivacyPrefs('u1')).toEqual({ loginProtect: true, rememberGuide: true })
    expect(isGuideMemoryEnabled('u1')).toBe(true)
  })

  it('keeps prefs per user', () => {
    writePrivacyPrefs({ loginProtect: false, rememberGuide: false }, 'u1')
    expect(isGuideMemoryEnabled('u1')).toBe(false)
    expect(isGuideMemoryEnabled('u2')).toBe(true)
  })
})

describe('clearGuideSessions', () => {
  it('removes only GUIDE records for that user', () => {
    upsertAssistantSession(
      {
        id: 'g1',
        title: '导购',
        preview: '露营',
        kind: 'GUIDE',
        mode: 'guide',
        updatedAt: '2026-09-21T00:00:00.000Z',
        messageCount: 2,
        citationCount: 0,
        preferenceTags: ['通勤', '耳机'],
        guideSnapshot: {
          messages: [{ id: 'm1', role: 'user', kind: 'text', text: '想买耳机' }],
          slots: { category: '耳机', scenario: '通勤' },
          round: 1,
          finished: false,
        },
      },
      'u1',
    )
    upsertAssistantSession(
      {
        id: 'c1',
        title: '保修',
        preview: '12 个月',
        kind: 'CHAT',
        mode: 'chat',
        updatedAt: '2026-09-21T01:00:00.000Z',
        messageCount: 2,
        citationCount: 1,
      },
      'u1',
    )
    clearGuideSessions('u1')
    const next = listAssistantSessions('u1')
    expect(next.map((item) => item.id)).toEqual(['c1'])
  })
})

describe('sessionPreview', () => {
  it('summarizes guide rounds and recommendations from snapshot', () => {
    expect(
      sessionPreview({
        id: 'g2',
        title: '露营电源',
        preview: '露营',
        kind: 'GUIDE',
        mode: 'guide',
        updatedAt: '2026-09-22T00:00:00.000Z',
        messageCount: 6,
        citationCount: 0,
        guideSnapshot: {
          messages: [
            { role: 'assistant', text: '推荐', recommendations: [{ id: '1' }, { id: '2' }, { id: '3' }] },
          ],
          slots: {},
          round: 3,
          finished: true,
        },
      }),
    ).toBe('3 轮需求确认 · 推荐 3 款 · 推荐已生成')
  })
})

describe('guide session snapshot', () => {
  it('keeps preference tags and messages for restore', () => {
    upsertAssistantSession(
      {
        id: 'g2',
        title: '想买耳机',
        preview: '预算一千',
        kind: 'GUIDE',
        mode: 'guide',
        updatedAt: '2026-09-22T00:00:00.000Z',
        messageCount: 3,
        citationCount: 0,
        preferenceTags: ['通勤', '耳机', '性价比优先'],
        guideSnapshot: {
          messages: [
            { id: 'a1', role: 'assistant', kind: 'text', text: '你好' },
            { id: 'u1', role: 'user', kind: 'text', text: '想买耳机' },
          ],
          slots: { category: '耳机', scenario: '通勤', preference: '性价比优先' },
          round: 2,
          finished: false,
        },
      },
      'u1',
    )
    const saved = listAssistantSessions('u1')[0]
    expect(saved?.preferenceTags).toEqual(['通勤', '耳机', '性价比优先'])
    expect(saved?.guideSnapshot?.messages).toHaveLength(2)
    expect(saved?.guideSnapshot?.slots.category).toBe('耳机')
  })
})
