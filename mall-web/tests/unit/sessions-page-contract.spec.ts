import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import {
  INITIAL_DEMO_SESSIONS,
  listAssistantSessions,
  seedDemoSessionsIfEmpty,
  sessionKindClass,
  sessionKindLabel,
  sessionPreview,
  upsertAssistantSession,
  type AssistantSessionRecord,
} from '@/utils/assistant-sessions'

describe('C15 AI会话历史与个人中心导购偏好契约测试', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    localStorage.clear()
  })

  it('初始原型演示会话集（INITIAL_DEMO_SESSIONS）结构完整对齐 sessions.html', () => {
    expect(INITIAL_DEMO_SESSIONS).toHaveLength(6)

    const guideSession = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'GUIDE')
    expect(guideSession).toBeDefined()
    expect(guideSession?.title).toBe('露营电源选购')
    expect(guideSession?.mode).toBe('guide')
    expect(guideSession?.preferenceTags).toEqual(['通勤降噪', '桌面办公', '轻量出行'])
    expect(guideSession?.guideSnapshot?.round).toBe(3)
    expect(guideSession?.guideSnapshot?.finished).toBe(true)

    const chatSessions = INITIAL_DEMO_SESSIONS.filter((s) => s.kind === 'CHAT')
    expect(chatSessions).toHaveLength(3)
    expect(chatSessions.map((s) => s.title)).toEqual([
      '通勤降噪耳机怎么选？',
      '智听 Pro 的保修政策是什么？',
      'K87 机械键盘支持热插拔与背光吗？',
    ])

    const refusedSession = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'REFUSED')
    expect(refusedSession).toBeDefined()
    expect(refusedSession?.title).toContain('治脱发的神药')

    const orderSession = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'ORDER')
    expect(orderSession).toBeDefined()
    expect(orderSession?.title).toContain('ZG2026082500007')
  })

  it('seedDemoSessionsIfEmpty 仅在用户存储为空时播种，非空时不覆盖已有会话', () => {
    expect(listAssistantSessions('user_test')).toHaveLength(0)

    // 1. 首次为空，自动播种 6 条演示会话
    const seeded = seedDemoSessionsIfEmpty('user_test')
    expect(seeded).toHaveLength(6)
    expect(listAssistantSessions('user_test')).toHaveLength(6)

    // 2. 新增自定义会话
    const custom: AssistantSessionRecord = {
      id: 'sess-custom-01',
      title: '自定义测试会话',
      preview: '测试内容',
      kind: 'CHAT',
      mode: 'chat',
      updatedAt: new Date().toISOString(),
      messageCount: 1,
      citationCount: 0,
    }
    upsertAssistantSession(custom, 'user_test')
    expect(listAssistantSessions('user_test')).toHaveLength(7)

    // 3. 再次调用 seedDemoSessionsIfEmpty，保持已有 7 条不变，不被重置
    const secondCall = seedDemoSessionsIfEmpty('user_test')
    expect(secondCall).toHaveLength(7)
    expect(listAssistantSessions('user_test')).toHaveLength(7)
  })

  it('会话分类 Tab 过滤规则契约（ALL=6，GUIDE=1，CHAT=3）', () => {
    const list = seedDemoSessionsIfEmpty('user_tab_test')
    expect(list).toHaveLength(6)

    function matchesTab(item: AssistantSessionRecord, tab: 'ALL' | 'GUIDE' | 'CHAT') {
      if (tab === 'ALL') return true
      if (tab === 'GUIDE') return item.kind === 'GUIDE'
      return item.kind === 'CHAT'
    }

    const allVisible = list.filter((item) => matchesTab(item, 'ALL'))
    expect(allVisible).toHaveLength(6)

    const guideVisible = list.filter((item) => matchesTab(item, 'GUIDE'))
    expect(guideVisible).toHaveLength(1)
    expect(guideVisible[0].title).toBe('露营电源选购')

    const chatVisible = list.filter((item) => matchesTab(item, 'CHAT'))
    expect(chatVisible).toHaveLength(3)
    expect(chatVisible.every((item) => item.kind === 'CHAT')).toBe(true)
  })

  it('会话类型标签与视觉样式（sessionKindLabel / sessionKindClass）契约', () => {
    expect(sessionKindLabel('GUIDE')).toBe('导购')
    expect(sessionKindLabel('CHAT')).toBe('商品问答')
    expect(sessionKindLabel('REFUSED')).toBe('已拒答')
    expect(sessionKindLabel('ORDER')).toBe('订单查询')

    expect(sessionKindClass('GUIDE')).toBe('tag tag--orange')
    expect(sessionKindClass('ORDER')).toBe('tag tag--green')
    expect(sessionKindClass('CHAT')).toBe('tag tag--gray')
    expect(sessionKindClass('REFUSED')).toBe('tag tag--gray')
  })

  it('会话列表摘要文本格式化（sessionPreview）涵盖导购、拒答、订单与引用问答', () => {
    const demoGuide = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'GUIDE')!
    expect(sessionPreview(demoGuide)).toBe('3 轮需求确认 · 推荐 3 款 · 推荐已生成')

    const demoRefused = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'REFUSED')!
    expect(sessionPreview(demoRefused)).toContain('超出购物助手服务边界')

    const demoOrder = INITIAL_DEMO_SESSIONS.find((s) => s.kind === 'ORDER')!
    expect(sessionPreview(demoOrder)).toBe('实时物流查询 · 2 条消息')

    const demoChatWithCitations = INITIAL_DEMO_SESSIONS.find((s) => s.id === 'sess-demo-01')!
    expect(sessionPreview(demoChatWithCitations)).toBe('12 条消息 · 3 个引用来源')
  })
})
