import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  formatTicketPriorityTag,
  formatTicketStatusTag,
  canTakeoverTicket,
  DEMO_INBOX_TICKETS,
  DEMO_CS_STATS,
} from '@/views/cs/inbox-data'
import { adminCsApi } from '@/api/admin-cs'

describe('B14 咨询队列与 B15 会话接管台契约测试 (inbox.html & takeover.html)', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('B14 与 B15 路由应正确配置并对齐原型元数据', () => {
    const inboxRoute = children.find((r) => r.path === '/cs/inbox')
    expect(inboxRoute).toBeDefined()
    expect(inboxRoute?.meta?.title).toBe('咨询队列')
    expect(inboxRoute?.meta?.prototypePage).toBe('inbox.html')
    expect(inboxRoute?.meta?.prototypeGroup).toBe('客服与质量')

    const takeoverRoute = children.find((r) => r.path === '/cs/takeover')
    expect(takeoverRoute).toBeDefined()
    expect(takeoverRoute?.meta?.title).toBe('会话接管台')
    expect(takeoverRoute?.meta?.prototypePage).toBe('takeover.html')
    expect(takeoverRoute?.meta?.prototypeGroup).toBe('客服与质量')
  })

  it('工单优先级标签样式映射契约应符合视觉规范（高红/中黄/低灰）', () => {
    const high = formatTicketPriorityTag('HIGH')
    expect(high.label).toBe('高')
    expect(high.tagClass).toBe('tag--red')
    expect(high.buttonClass).toBe('btn--cta')

    const med = formatTicketPriorityTag('MEDIUM')
    expect(med.label).toBe('中')
    expect(med.tagClass).toBe('tag--amber')
    expect(med.buttonClass).toBe('btn--primary')

    const low = formatTicketPriorityTag('LOW')
    expect(low.label).toBe('低')
    expect(low.tagClass).toBe('tag--gray')
    expect(low.buttonClass).toBe('btn--primary')
  })

  it('工单状态标签应正确反映待接管、处理中与已办结', () => {
    expect(formatTicketStatusTag('WAITING').label).toBe('待接管')
    expect(formatTicketStatusTag('IN_PROGRESS').label).toBe('处理中')
    expect(formatTicketStatusTag('RESOLVED').label).toBe('已办结')
  })

  it('客服坐席 0/1 独占工单接管规则校验应严格生效', () => {
    // 坐席当前空闲，允许接管任何工单
    expect(canTakeoverTicket(null, 'C-8821').allowed).toBe(true)

    // 坐席正在处理该工单，允许继续进入
    expect(canTakeoverTicket('C-8821', 'C-8821').allowed).toBe(true)

    // 坐席已有活动工单，阻止接管新工单并给出 PRD 解释
    const conflict = canTakeoverTicket('C-8821', 'C-8817')
    expect(conflict.allowed).toBe(false)
    expect(conflict.reason).toContain('C-8821')
    expect(conflict.reason).toContain('0/1 约束')
  })

  it('原型基线数据集 DEMO_INBOX_TICKETS 应严格对齐原型 inbox.html', () => {
    expect(DEMO_INBOX_TICKETS.length).toBe(3)

    const first = DEMO_INBOX_TICKETS[0]
    expect(first.id).toBe('C-8821')
    expect(first.priority).toBe('HIGH')
    expect(first.channel).toBe('商品详情页抽屉')
    expect(first.triggerReason).toBe('NEGATIVE_FEEDBACK')
    expect(first.triggerReasonLabel).toBe('用户连续 2 次点踩')
    expect(first.associatedProduct).toBe('智听 Pro 降噪耳机')

    const second = DEMO_INBOX_TICKETS[1]
    expect(second.id).toBe('C-8817')
    expect(second.priority).toBe('MEDIUM')
    expect(second.triggerReason).toBe('LOW_CONFIDENCE')

    const third = DEMO_INBOX_TICKETS[2]
    expect(third.id).toBe('C-8812')
    expect(third.priority).toBe('LOW')
    expect(third.triggerReason).toBe('USER_REQUEST')
  })

  it('原型基线统计 DEMO_CS_STATS 应与原型完全一致', () => {
    expect(DEMO_CS_STATS.todayTakeoverCount).toBe(14)
    expect(DEMO_CS_STATS.avgResponseSeconds).toBe(42)
    expect(DEMO_CS_STATS.aiResolutionRate).toBe(89.4)
    expect(DEMO_CS_STATS.queueLength).toBe(3)
    expect(DEMO_CS_STATS.highPriorityCount).toBe(1)
  })

  it('adminCsApi 应具备完整的接管生命周期方法', () => {
    expect(typeof adminCsApi.getInbox).toBe('function')
    expect(typeof adminCsApi.getStats).toBe('function')
    expect(typeof adminCsApi.getActiveTicketId).toBe('function')
    expect(typeof adminCsApi.takeover).toBe('function')
    expect(typeof adminCsApi.getDetail).toBe('function')
    expect(typeof adminCsApi.sendMessage).toBe('function')
    expect(typeof adminCsApi.endTakeover).toBe('function')
  })
})
