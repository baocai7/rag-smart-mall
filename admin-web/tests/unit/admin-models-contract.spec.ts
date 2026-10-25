import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  calculateBudgetPercent,
  DEFAULT_PROMPT_VERSIONS,
  evaluateGoldenSetPass,
  formatModelStatusTag,
  formatPromptStatusTag,
  formatTokens,
  GOLDEN_SET_PASS_THRESHOLD,
  PROTOTYPE_DEMO_BUDGET,
  PROTOTYPE_DEMO_MODELS,
} from '@/views/governance/models-data'

describe('B20/B22 模型与 Prompt 配置 (models.html) 领域模型与黄金集测试门禁', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('模型与 Prompt 配置路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/governance/models')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('模型 / Prompt')
    expect(route?.meta?.prototypePage).toBe('models.html')
    expect(route?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('Prompt 状态标签准确反映已激活、草稿与已归档', () => {
    expect(formatPromptStatusTag('ACTIVE')).toEqual({ label: '已激活', tagClass: 'tag--green' })
    expect(formatPromptStatusTag('DRAFT')).toEqual({ label: '草稿', tagClass: 'tag--amber' })
    expect(formatPromptStatusTag('ARCHIVED')).toEqual({ label: '已归档', tagClass: 'tag--gray' })
  })

  it('Model 状态标签准确反映 ACTIVE、STANDBY 与 INACTIVE', () => {
    expect(formatModelStatusTag('ACTIVE')).toEqual({ label: 'ACTIVE', tagClass: 'tag--green' })
    expect(formatModelStatusTag('STANDBY')).toEqual({ label: '未启用', tagClass: 'tag--gray' })
    expect(formatModelStatusTag('INACTIVE')).toEqual({ label: '已停用', tagClass: 'tag--red' })
  })

  it('黄金集测试评估函数严格执行 ≥95% 准入红线', () => {
    expect(GOLDEN_SET_PASS_THRESHOLD).toBe(0.95)

    // 115 / 120 = 95.8% -> 通过
    const res1 = evaluateGoldenSetPass(115, 120)
    expect(res1.passed).toBe(true)
    expect(res1.text).toContain('黄金集 115/120 通过')

    // 112 / 120 = 93.3% -> 未通过
    const res2 = evaluateGoldenSetPass(112, 120)
    expect(res2.passed).toBe(false)
    expect(res2.text).toContain('未通过（112/120，93.3%）')

    // 110 / 120 = 91.7% -> 未通过
    const res3 = evaluateGoldenSetPass(110, 120)
    expect(res3.passed).toBe(false)
    expect(res3.text).toContain('未通过')
  })

  it('默认版本列表完整包含原型 v5(ACTIVE)、v6(DRAFT) 与 v4(ARCHIVED)', () => {
    expect(DEFAULT_PROMPT_VERSIONS).toHaveLength(3)

    const v5 = DEFAULT_PROMPT_VERSIONS.find((v) => v.versionNo === 5)
    expect(v5?.status).toBe('ACTIVE')
    expect(evaluateGoldenSetPass(v5!.goldenPassed, v5!.goldenTotal).passed).toBe(true)

    const v6 = DEFAULT_PROMPT_VERSIONS.find((v) => v.versionNo === 6)
    expect(v6?.status).toBe('DRAFT')
    expect(evaluateGoldenSetPass(v6!.goldenPassed, v6!.goldenTotal).passed).toBe(false)

    const v4 = DEFAULT_PROMPT_VERSIONS.find((v) => v.versionNo === 4)
    expect(v4?.status).toBe('ARCHIVED')
  })

  it('原型模型档案列表完整覆盖主对话模型、备用通道与向量嵌入模型', () => {
    expect(PROTOTYPE_DEMO_MODELS).toHaveLength(3)

    const chatPrimary = PROTOTYPE_DEMO_MODELS.find((m) => m.capability === 'CHAT' && m.status === 'ACTIVE')
    expect(chatPrimary).toBeDefined()
    expect(chatPrimary?.isPrimary).toBe(true)
    expect(chatPrimary?.maskedApiKey).toMatch(/^sk-•+/)
    expect(chatPrimary?.temperature).toBe(0.7)
    expect(chatPrimary?.topP).toBe(0.85)
    expect(chatPrimary?.streamEnabled).toBe(true)

    const standby = PROTOTYPE_DEMO_MODELS.find((m) => m.status === 'STANDBY')
    expect(standby).toBeDefined()
    expect(standby?.modelName).toBe('qwen-plus')

    const embedding = PROTOTYPE_DEMO_MODELS.find((m) => m.capability === 'EMBEDDING')
    expect(embedding).toBeDefined()
    expect(embedding?.embeddingDims).toBe(1536)
  })

  it('预算计算与格式化工具函数计算精准', () => {
    expect(calculateBudgetPercent(128450, 500000)).toBe(25.7)
    expect(calculateBudgetPercent(421000, 1000000)).toBe(42.1)
    expect(calculateBudgetPercent(0, 500000)).toBe(0)
    expect(calculateBudgetPercent(600000, 500000)).toBe(100)

    expect(formatTokens(500000)).toBe('500,000')
    expect(formatTokens(128450)).toBe('128,450')

    expect(PROTOTYPE_DEMO_BUDGET.chatLimit).toBe(500000)
    expect(PROTOTYPE_DEMO_BUDGET.embeddingLimit).toBe(1000000)
  })
})
