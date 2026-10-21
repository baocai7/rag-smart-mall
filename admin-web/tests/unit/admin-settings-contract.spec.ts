import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminModelBudgetApi } from '@/api/admin-model-budget'
import {
  formatConfigVersionTag,
  INITIAL_FEATURE_TOGGLES,
  INITIAL_SETTING_LIMITS,
  INITIAL_TIMELINE_ITEMS,
  validateSettingLimits,
} from '@/views/governance/settings-data'

describe('B21 系统参数与配额 (settings.html) 领域模型与发布校验', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('系统参数路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/governance/settings')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('系统参数')
    expect(route?.meta?.prototypePage).toBe('settings.html')
    expect(route?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('功能开关默认值符合原型全量开放基线', () => {
    expect(INITIAL_FEATURE_TOGGLES.aiChat).toBe(true)
    expect(INITIAL_FEATURE_TOGGLES.aiGuide).toBe(true)
    expect(INITIAL_FEATURE_TOGGLES.recommendation).toBe(true)
    expect(INITIAL_FEATURE_TOGGLES.guestAiChat).toBe(true)
  })

  it('限额与降级基线值与原型完全匹配', () => {
    expect(INITIAL_SETTING_LIMITS.guestRateLimit).toBe(20)
    expect(INITIAL_SETTING_LIMITS.userRateLimit).toBe(100)
    expect(INITIAL_SETTING_LIMITS.maxCitations).toBe(5)
    expect(INITIAL_SETTING_LIMITS.modelTimeoutSeconds).toBe(15)
    expect(INITIAL_SETTING_LIMITS.orderRetentionMinutes).toBe(30)
  })

  it('限额校验函数严格拦截非法值与不合逻辑配置', () => {
    // 正常配置
    expect(validateSettingLimits(INITIAL_SETTING_LIMITS).valid).toBe(true)

    // 游客限流为 0 或负数
    expect(
      validateSettingLimits({ ...INITIAL_SETTING_LIMITS, guestRateLimit: 0 }).valid,
    ).toBe(false)

    // 登录用户限流低于游客限流
    expect(
      validateSettingLimits({ ...INITIAL_SETTING_LIMITS, userRateLimit: 10, guestRateLimit: 20 }).valid,
    ).toBe(false)

    // 最大引用数超过 10
    expect(
      validateSettingLimits({ ...INITIAL_SETTING_LIMITS, maxCitations: 15 }).valid,
    ).toBe(false)

    // 超时阈值小于 3 秒
    expect(
      validateSettingLimits({ ...INITIAL_SETTING_LIMITS, modelTimeoutSeconds: 2 }).valid,
    ).toBe(false)
  })

  it('配置版本标签正确格式化版本号与状态', () => {
    expect(formatConfigVersionTag(23, true)).toBe('配置版本 v23 · 已发布')
    expect(formatConfigVersionTag(24, false)).toBe('配置版本 v24 · 草稿')
  })

  it('配置变更历史时间轴包含 v23、v22 与 v21 历史记录', () => {
    expect(INITIAL_TIMELINE_ITEMS.length).toBeGreaterThanOrEqual(3)
    expect(INITIAL_TIMELINE_ITEMS[0].summary).toContain('v23')
    expect(INITIAL_TIMELINE_ITEMS[1].summary).toContain('v22')
    expect(INITIAL_TIMELINE_ITEMS[2].summary).toContain('v21')
  })

  it('adminModelBudgetApi 导出大模型预算快照接口', () => {
    expect(typeof adminModelBudgetApi.getSnapshot).toBe('function')
  })
})
