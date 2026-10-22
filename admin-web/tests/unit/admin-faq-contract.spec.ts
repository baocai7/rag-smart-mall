import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminFaqApi } from '@/api/admin-faq'
import {
  DEMO_FAQ_ITEMS,
  formatFaqStatusTag,
  formatFaqVersionDisplay,
  resolveFaqProductTitle,
} from '@/views/cs/faq-data'

describe('B16 FAQ 管理 (faq.html) 领域模型与 RAG 知识版本流转', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('FAQ 管理路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/cs/faq')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('FAQ 管理')
    expect(route?.meta?.prototypePage).toBe('faq.html')
    expect(route?.meta?.prototypeGroup).toBe('客服与质量')
  })

  it('FAQ 状态标签映射精准对应已发布、待审核与已停用', () => {
    expect(formatFaqStatusTag('ACTIVE')).toEqual({ label: '已发布', tagClass: 'tag--green' })
    expect(formatFaqStatusTag('SUBMITTED')).toEqual({ label: '待审核', tagClass: 'tag--amber' })
    expect(formatFaqStatusTag('DRAFT')).toEqual({ label: '草稿', tagClass: 'tag--amber' })
    expect(formatFaqStatusTag('DISABLED')).toEqual({ label: '已停用', tagClass: 'tag--gray' })
  })

  it('FAQ 版本展示格式化准确反映生效与草稿版本', () => {
    expect(formatFaqVersionDisplay({ activeVersionNo: 2, latestVersionNo: 2 })).toBe('v2')
    expect(formatFaqVersionDisplay({ activeVersionNo: null, latestVersionNo: 3 })).toBe('v3 草稿')
    expect(formatFaqVersionDisplay({ activeVersionNo: null, latestVersionNo: null })).toBe('—')
  })

  it('适用商品名称解析器正确映射特定商品与全店通用', () => {
    expect(resolveFaqProductTitle('prod-001')).toBe('智听 Pro')
    expect(resolveFaqProductTitle('prod-002')).toBe('智能香薰灯')
    expect(resolveFaqProductTitle('prod-003')).toBe('K87 键盘')
    expect(resolveFaqProductTitle(null)).toBe('全店通用')
    expect(resolveFaqProductTitle('')).toBe('全店通用')
  })

  it('原型 4 条基线问答用例完整对齐', () => {
    expect(DEMO_FAQ_ITEMS).toHaveLength(4)

    const ztPro = DEMO_FAQ_ITEMS.find((f) => f.title.includes('智听 Pro'))
    expect(ztPro?.status).toBe('ACTIVE')
    expect(ztPro?.versionLabel).toBe('v2')
    expect(ztPro?.hits7DaysText).toBe('128')

    const return7d = DEMO_FAQ_ITEMS.find((f) => f.title.includes('7 天无理由'))
    expect(return7d?.status).toBe('SUBMITTED')
    expect(return7d?.versionLabel).toBe('v3 草稿')

    const k87 = DEMO_FAQ_ITEMS.find((f) => f.title.includes('K87'))
    expect(k87?.status).toBe('DISABLED')
  })

  it('adminFaqApi 完整导出查询、详情、创建与审核发布接口', () => {
    expect(typeof adminFaqApi.list).toBe('function')
    expect(typeof adminFaqApi.detail).toBe('function')
    expect(typeof adminFaqApi.create).toBe('function')
    expect(typeof adminFaqApi.submitVersion).toBe('function')
    expect(typeof adminFaqApi.approveVersion).toBe('function')
  })
})
