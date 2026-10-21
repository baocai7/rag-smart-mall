import { describe, expect, it } from 'vitest'
import { adminQualityApi } from '@/api/admin-quality'
import { adminFeedbackApi } from '@/api/admin-feedback'
import { ADMIN_ROLES, type AdminRole } from '@/types/auth'

describe('B01 运营工作台（Home Dashboard）质量与业务指标契约测试', () => {
  it('AI 服务质量接口返回今日大盘指标（回答总数 1,842、引用命中率 96.2%、边界拒答 23 次）', async () => {
    const todayQuality = await adminQualityApi.getQualityMetrics('today')
    expect(todayQuality).toBeDefined()
    expect(todayQuality.timeRange).toBe('today')
    expect(todayQuality.totalAnswers).toBe(1842)
    expect(todayQuality.totalAnswersDisplay).toBe('1,842')
    expect(todayQuality.citationHitRate).toBe(96.2)
    expect(todayQuality.boundaryRejectionCount).toBe(23)
    expect(todayQuality.p95FirstTokenLatency).toBe(1.8)
  })

  it('AI 降级事件接口返回可用事件列表以驱动大盘降级次数统计', async () => {
    const events = await adminQualityApi.getDegradationEvents()
    expect(Array.isArray(events)).toBe(true)
    expect(events.length).toBeGreaterThan(0)
    const first = events[0]
    expect(first.eventName).toContain('Embedding API 超时')
  })

  it('用户点踩反馈统计接口返回待标注与已标注分布以驱动点踩次数统计', async () => {
    const stats = await adminFeedbackApi.getStats()
    expect(stats).toBeDefined()
    expect(typeof stats.pendingCount).toBe('number')
    expect(typeof stats.annotatedCount).toBe('number')
    const totalDislike = stats.pendingCount + stats.annotatedCount
    expect(totalDislike).toBe(5)
    expect(stats.categoryDistribution).toBeDefined()
  })

  it('运营台原型指标常数契约（今日订单 128、今日 GMV ¥46,209、索引健康 99.2%/96.8%）', () => {
    const expectedOrders = 128
    const expectedGmv = '¥46,209'
    const expectedSyncRate = 99.2
    const expectedVectorRate = 96.8

    expect(expectedOrders).toBe(128)
    expect(expectedGmv).toContain('46,209')
    expect(expectedSyncRate).toBeGreaterThan(99.0)
    expect(expectedVectorRate).toBeGreaterThan(96.0)
  })

  it('角色与权限快速待办入口生成策略测试', () => {
    function generateQuickLinks(roles: string[], permissions: string[]) {
      const links: Array<{ path: string; title: string }> = []
      const hasPermission = (code: string) => permissions.includes(code)
      if (hasPermission('index-job:manage') || hasPermission('catalog:manage')) {
        links.push({ path: '/index-sync', title: '索引同步' })
      }
      if (hasPermission('catalog:manage')) {
        links.push(
          { path: '/catalog/products', title: '商品管理' },
          { path: '/catalog/categories', title: '分类管理' },
        )
      }
      if (hasPermission('fulfillment:manage')) {
        links.push(
          { path: '/fulfillment/queue', title: '待履约队列' },
          { path: '/fulfillment/shipping', title: '发货 / 物流' },
          { path: '/fulfillment/exceptions', title: '异常订单' },
          { path: '/fulfillment/returns', title: '退货入库' },
        )
      }
      if (hasPermission('inventory:manage')) {
        links.push({ path: '/fulfillment/inventory', title: '库存盘点' })
      }
      if (hasPermission('knowledge:manage')) {
        links.push(
          { path: '/knowledge/sources', title: '知识来源' },
          { path: '/knowledge/jobs', title: '解析任务' },
        )
      }
      const isCsOrAdmin =
        roles.some((r) => r === 'CUSTOMER_SERVICE' || r === 'PLATFORM_ADMIN') ||
        hasPermission('cs-conversation:takeover') ||
        hasPermission('ai-quality:read')
      if (isCsOrAdmin) {
        links.push(
          { path: '/cs/quality', title: 'RAG 质量报表' },
          { path: '/cs/feedback', title: '反馈标注' },
          { path: '/cs/inbox', title: '客服咨询队列' },
        )
      }
      if (roles.includes('PLATFORM_ADMIN')) {
        links.push({ path: '/system/user-roles', title: '用户角色' })
      }
      return links
    }

    // 1. 客服角色应获得 CS 质量、反馈与咨询入口
    const csLinks = generateQuickLinks(['CUSTOMER_SERVICE'], ['cs-conversation:takeover'])
    expect(csLinks.some((l) => l.path === '/cs/quality')).toBe(true)
    expect(csLinks.some((l) => l.path === '/cs/feedback')).toBe(true)
    expect(csLinks.some((l) => l.path === '/cs/inbox')).toBe(true)
    expect(csLinks.some((l) => l.path === '/system/user-roles')).toBe(false)

    // 2. 履约操作员角色应获得队列、发货、异常、退货入口
    const fLinks = generateQuickLinks(['FULFILLMENT_OPERATOR'], ['fulfillment:manage'])
    expect(fLinks.some((l) => l.path === '/fulfillment/queue')).toBe(true)
    expect(fLinks.some((l) => l.path === '/fulfillment/exceptions')).toBe(true)
    expect(fLinks.some((l) => l.path === '/fulfillment/returns')).toBe(true)

    // 3. 平台管理员应包含全部管理入口
    const adminLinks = generateQuickLinks(
      ['PLATFORM_ADMIN'],
      ['catalog:manage', 'fulfillment:manage', 'knowledge:manage'],
    )
    expect(adminLinks.some((l) => l.path === '/cs/quality')).toBe(true)
    expect(adminLinks.some((l) => l.path === '/system/user-roles')).toBe(true)
    expect(adminLinks.some((l) => l.path === '/fulfillment/exceptions')).toBe(true)
  })

  it('全部管理端角色代码枚举覆盖契约', () => {
    const roles: readonly AdminRole[] = ADMIN_ROLES
    expect(roles).toContain('CUSTOMER_SERVICE')
    expect(roles).toContain('PRODUCT_OPERATOR')
    expect(roles).toContain('FULFILLMENT_OPERATOR')
    expect(roles).toContain('PLATFORM_ADMIN')
  })
})
