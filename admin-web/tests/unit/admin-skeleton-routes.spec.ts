import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'

describe('Admin B-端骨架路由契约', () => {
  const mainRoute = routes.find(r => r.path === '/')
  const children = mainRoute?.children || []

  it('履约异常与退货入库骨架路由已注册', () => {
    const exRoute = children.find(r => r.path === '/fulfillment/exceptions')
    expect(exRoute).toBeDefined()
    expect(exRoute?.meta?.title).toBe('异常订单')
    expect(exRoute?.meta?.prototypePage).toBe('exceptions.html')

    const retRoute = children.find(r => r.path === '/fulfillment/returns')
    expect(retRoute).toBeDefined()
    expect(retRoute?.meta?.title).toBe('退货入库')
    expect(retRoute?.meta?.prototypePage).toBe('returns.html')
  })

  it('客服与质量全部骨架路由已注册（inbox/takeover/faq/feedback/quality/golden-set）', () => {
    const csSpecs = [
      { path: '/cs/inbox', title: '咨询队列', page: 'inbox.html' },
      { path: '/cs/takeover', title: '会话接管台', page: 'takeover.html' },
      { path: '/cs/faq', title: 'FAQ 管理', page: 'faq.html' },
      { path: '/cs/feedback', title: '反馈标注', page: 'feedback.html' },
      { path: '/cs/quality', title: 'RAG 质量报表', page: 'quality.html' },
      { path: '/cs/golden-set', title: '黄金问题集', page: 'golden-set.html' },
    ]

    for (const spec of csSpecs) {
      const route = children.find(r => r.path === spec.path)
      expect(route).toBeDefined()
      expect(route?.meta?.title).toBe(spec.title)
      expect(route?.meta?.prototypePage).toBe(spec.page)
    }
  })

  it('平台治理全部骨架路由已注册（settings/models/mcp/health/audit/analytics）', () => {
    const govSpecs = [
      { path: '/governance/settings', title: '系统参数', page: 'settings.html' },
      { path: '/governance/models', title: '模型 / Prompt', page: 'models.html' },
      { path: '/governance/mcp', title: 'MCP 工具策略', page: 'mcp.html' },
      { path: '/governance/health', title: '健康与任务', page: 'health.html' },
      { path: '/governance/audit', title: '审计日志', page: 'audit.html' },
      { path: '/governance/analytics', title: '搜索分析', page: 'analytics.html' },
    ]

    for (const spec of govSpecs) {
      const route = children.find(r => r.path === spec.path)
      expect(route).toBeDefined()
      expect(route?.meta?.title).toBe(spec.title)
      expect(route?.meta?.prototypePage).toBe(spec.page)
    }
  })

  it('所有 14 个骨架与规范组件均可正常动态加载', async () => {
    const allSkeletonPaths = [
      '/fulfillment/exceptions',
      '/fulfillment/returns',
      '/cs/inbox',
      '/cs/takeover',
      '/cs/faq',
      '/cs/feedback',
      '/cs/quality',
      '/cs/golden-set',
      '/governance/settings',
      '/governance/models',
      '/governance/mcp',
      '/governance/health',
      '/governance/audit',
      '/governance/analytics',
    ]

    for (const path of allSkeletonPaths) {
      const route = children.find(r => r.path === path)
      expect(route).toBeDefined()
      expect(typeof route?.component).toBe('function')
      const mod = await (route!.component as () => Promise<unknown>)()
      expect(mod).toBeDefined()
    }
  })
})
