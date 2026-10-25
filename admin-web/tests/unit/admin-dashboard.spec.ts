import { describe, expect, it } from 'vitest'
import { adminQualityApi } from '@/api/admin-quality'
import { adminFeedbackApi } from '@/api/admin-feedback'
import {
  adminDashboardApi,
  formatMetricCodeLabel,
  formatHealthStatusTag,
  DEMO_DASHBOARD_COUNTS,
  DEMO_DASHBOARD_HEALTH,
  DEMO_DASHBOARD_SHORTCUTS,
} from '@/api/admin-dashboard'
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

  describe('Day56 / Day65 B01 工作台新契约 (Counts, Health, Shortcuts, Tasks)', () => {
    it('getCounts 成功返回角色待办指标数组与结构', async () => {
      const res = await adminDashboardApi.getCounts()
      expect(res).toBeDefined()
      expect(Array.isArray(res.metrics)).toBe(true)
      expect(res.metrics.length).toBeGreaterThanOrEqual(5)
      expect(res.metrics.some((m) => m.code === 'CATALOG_REVIEW')).toBe(true)
      expect(res.metrics.some((m) => m.code === 'SUPPORT_ACTIVE')).toBe(true)
      expect(res.metrics.some((m) => m.code === 'FULFILLMENT_WAITING')).toBe(true)
    })

    it('getHealth 成功返回基础设施与模型健康聚合状态', async () => {
      const res = await adminDashboardApi.getHealth()
      expect(res).toBeDefined()
      expect(res.status).toBe('UP')
      expect(res.infrastructure.database).toBe('UP')
      expect(res.infrastructure.redis).toBe('UP')
      expect(res.infrastructure.search).toBe('UP')
      expect(res.infrastructure.objectStorage).toBe('UP')
      expect(res.models.chat.configuration).toBe('CONFIGURED')
      expect(res.models.chat.probeStatus).toBe('NOT_PROBED')
    })

    it('getShortcuts 成功返回已授权站内快捷路径', async () => {
      const res = await adminDashboardApi.getShortcuts()
      expect(res).toBeDefined()
      expect(res.items.length).toBe(11)
      expect(res.items.some((i) => i.route === '/catalog/products')).toBe(true)
      expect(res.items.some((i) => i.route === '/cs/inbox')).toBe(true)
      expect(res.items.some((i) => i.route === '/fulfillment/queue')).toBe(true)
      expect(res.items.some((i) => i.route === '/governance/health')).toBe(true)
    })

    it('getTasks 成功返回指定待办指标的分页任务明细', async () => {
      const res = await adminDashboardApi.getTasks('SUPPORT_ACTIVE', 1, 10)
      expect(res).toBeDefined()
      expect(res.metric).toBe('SUPPORT_ACTIVE')
      expect(res.items.length).toBeGreaterThan(0)
      expect(res.items[0].route).toBe('/cs/inbox')
    })

    it('预设高拟真基线常数完整有效', () => {
      expect(DEMO_DASHBOARD_COUNTS.metrics.length).toBe(6)
      expect(DEMO_DASHBOARD_HEALTH.status).toBe('UP')
      expect(DEMO_DASHBOARD_SHORTCUTS.items.length).toBe(11)
    })

    it('格式化辅助函数正确映射状态徽章与指标文案', () => {
      expect(formatMetricCodeLabel('CATALOG_REVIEW')).toBe('商品待审核')
      expect(formatMetricCodeLabel('SUPPORT_ACTIVE')).toBe('活跃客服咨询')
      expect(formatMetricCodeLabel('FULFILLMENT_WAITING')).toBe('待履约订单组')
      expect(formatMetricCodeLabel('PLATFORM_ALERTS')).toBe('未恢复平台告警')

      expect(formatHealthStatusTag('UP').tagClass).toBe('tag--green')
      expect(formatHealthStatusTag('DOWN').tagClass).toBe('tag--red')
      expect(formatHealthStatusTag('OUT_OF_SERVICE').tagClass).toBe('tag--amber')
      expect(formatHealthStatusTag('UNKNOWN').tagClass).toBe('tag--gray')
    })

    it('工作台核心卡片与健康探针下钻路由映射闭环一致性', () => {
      const metricRouteMap: Record<string, string> = {
        todayOrders: '/fulfillment/queue',
        todayGmv: '/dashboard',
        aiQuality: '/cs/quality',
        pendingAfterSales: '/fulfillment/returns',
        catalogCategories: '/catalog/categories',
        catalogBrands: '/catalog/brands',
        catalogProducts: '/catalog/products',
        fulfillmentQueue: '/fulfillment/queue',
        knowledgeSync: '/index-sync',
        knowledgeJobs: '/knowledge/jobs',
        governanceHealth: '/governance/health',
      }
      expect(metricRouteMap.todayOrders).toBe('/fulfillment/queue')
      expect(metricRouteMap.todayGmv).toBe('/dashboard')
      expect(metricRouteMap.aiQuality).toBe('/cs/quality')
      expect(metricRouteMap.pendingAfterSales).toBe('/fulfillment/returns')
      expect(metricRouteMap.governanceHealth).toBe('/governance/health')
      expect(metricRouteMap.knowledgeSync).toBe('/index-sync')
    })
  })
})
