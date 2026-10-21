import { beforeEach, describe, expect, it } from 'vitest'
import { adminCsApi } from '@/api/admin-cs'

describe('Admin CS 咨询队列与人工接管台 (B14/B15)', () => {
  beforeEach(() => {
    adminCsApi.resetMockState()
  })

  it('getInbox 默认返回预设工单队列，并支持优先级筛选', async () => {
    const listRes = await adminCsApi.getInbox()
    expect(listRes.total).toBeGreaterThanOrEqual(3)
    expect(listRes.items.some(t => t.id === 'C-8821')).toBe(true)

    const highRes = await adminCsApi.getInbox({ priority: 'HIGH' })
    expect(highRes.items.every(t => t.priority === 'HIGH')).toBe(true)
  })

  it('getStats 返回坐席接管统计与排队数量', async () => {
    const stats = await adminCsApi.getStats()
    expect(stats.todayTakeoverCount).toBe(14)
    expect(stats.aiResolutionRate).toBe(89.4)
    expect(stats.queueLength).toBeGreaterThanOrEqual(0)
  })

  it('getDetail 返回工单上下文、多角色会话流与知识库建议', async () => {
    const detail = await adminCsApi.getDetail('C-8821')
    expect(detail.ticket.id).toBe('C-8821')
    expect(detail.messages.length).toBeGreaterThanOrEqual(3)
    expect(detail.messages.some(m => m.role === 'USER')).toBe(true)
    expect(detail.messages.some(m => m.role === 'ASSISTANT')).toBe(true)
    expect(detail.messages.some(m => m.role === 'AGENT')).toBe(true)
    expect(detail.aiSuggestion.source).toContain('智听 Pro 说明书')
  })

  it('严格实施 PRD 单一活动工单约束（0/1）：已有活动工单时再次接管抛出冲突异常', async () => {
    // 初始状态下坐席已持有 C-8821
    expect(adminCsApi.getActiveTicketId()).toBe('C-8821')

    // 尝试接管另一工单 C-8817 必须抛出冲突
    await expect(adminCsApi.takeover('C-8817')).rejects.toThrow('接管冲突')
  })

  it('办结释放工单后，能够接管新的工单并发送坐席回复', async () => {
    // 释放 C-8821
    const releaseRes = await adminCsApi.release('C-8821', 'RESOLVED')
    expect(releaseRes.success).toBe(true)
    expect(adminCsApi.getActiveTicketId()).toBeNull()

    // 此时接管 C-8817 成功
    const takeRes = await adminCsApi.takeover('C-8817')
    expect(takeRes.success).toBe(true)
    expect(adminCsApi.getActiveTicketId()).toBe('C-8817')

    // 发送客服回复
    const reply = await adminCsApi.sendReply('C-8817', '您好，退款已核实，预计明日原路返还')
    expect(reply.role).toBe('AGENT')
    expect(reply.content).toBe('您好，退款已核实，预计明日原路返还')

    const updatedDetail = await adminCsApi.getDetail('C-8817')
    expect(updatedDetail.messages.some(m => m.content === '您好，退款已核实，预计明日原路返还')).toBe(true)
  })
})
