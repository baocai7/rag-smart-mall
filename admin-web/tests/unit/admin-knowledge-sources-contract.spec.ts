import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  formatKnowledgeStatusTag,
  PROTOTYPE_DEMO_PARSING_JOB,
  PROTOTYPE_DEMO_SOURCES,
} from '@/views/knowledge/knowledge-sources-data'

describe('B06 知识来源管理 (knowledge.html) 领域模型与解析任务流水线契约', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('知识来源路由注册契约（对照 knowledge.html）', () => {
    const route = children.find((r) => r.path === '/knowledge/sources')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('知识来源')
    expect(route?.meta?.prototypePage).toBe('knowledge.html')
    expect(route?.meta?.prototypeGroup).toBe('知识库')
  })

  it('原型基准文档集（PROTOTYPE_DEMO_SOURCES）完整对齐 knowledge.html 5 条基准用例', () => {
    expect(PROTOTYPE_DEMO_SOURCES).toHaveLength(5)

    // 1. 智听 Pro 说明书
    const manual = PROTOTYPE_DEMO_SOURCES.find((s) => s.title.includes('智听 Pro 说明书'))
    expect(manual).toBeDefined()
    expect(manual?.associatedProductName).toBe('智听 Pro 降噪耳机')
    expect(manual?.activeVersionNo).toBe(3)
    expect(manual?.chunkCountText).toBe('86')
    expect(manual?.statusTagLabel).toBe('已生效')
    expect(manual?.statusTagClass).toBe('tag--green')
    expect(manual?.canRollback).toBe(true)

    // 2. 智听 Pro 售后政策
    const policy = PROTOTYPE_DEMO_SOURCES.find((s) => s.title.includes('售后政策'))
    expect(policy).toBeDefined()
    expect(policy?.chunkCountText).toBe('24')
    expect(policy?.statusTagLabel).toBe('已生效')

    // 3. 云文档键盘 K87 说明书（解析中）
    const parsing = PROTOTYPE_DEMO_SOURCES.find((s) => s.title.includes('K87'))
    expect(parsing).toBeDefined()
    expect(parsing?.statusTagLabel).toBe('解析中 62%')
    expect(parsing?.statusTagClass).toBe('tag--blue')
    expect(parsing?.progressPercent).toBe(62)

    // 4. 全平台 FAQ 合集（待审核）
    const faq = PROTOTYPE_DEMO_SOURCES.find((s) => s.title.includes('FAQ'))
    expect(faq).toBeDefined()
    expect(faq?.associatedProductName).toBe('全店通用')
    expect(faq?.statusTagLabel).toBe('待审核')
    expect(faq?.statusTagClass).toBe('tag--amber')
    expect(faq?.canAudit).toBe(true)

    // 5. 旧版音箱说明书（解析失败可重试）
    const failed = PROTOTYPE_DEMO_SOURCES.find((s) => s.title.includes('旧版音箱'))
    expect(failed).toBeDefined()
    expect(failed?.statusTagLabel).toBe('解析失败')
    expect(failed?.statusTagClass).toBe('tag--red')
    expect(failed?.canRetry).toBe(true)
  })

  it('实时解析进度任务卡片（PROTOTYPE_DEMO_PARSING_JOB）涵盖 5 步流转阶段', () => {
    expect(PROTOTYPE_DEMO_PARSING_JOB.jobNo).toBe('KB-JOB-20260901-006')
    expect(PROTOTYPE_DEMO_PARSING_JOB.fileName).toContain('K87 说明书.pdf')
    expect(PROTOTYPE_DEMO_PARSING_JOB.progressPercent).toBe(62)
    expect(PROTOTYPE_DEMO_PARSING_JOB.steps).toHaveLength(5)

    const stepLabels = PROTOTYPE_DEMO_PARSING_JOB.steps.map((s) => s.label)
    expect(stepLabels).toEqual(['文件提取', '文本切分', '向量化', '写入索引', '审核生效'])

    expect(PROTOTYPE_DEMO_PARSING_JOB.steps[0].status).toBe('done')
    expect(PROTOTYPE_DEMO_PARSING_JOB.steps[1].status).toBe('done')
    expect(PROTOTYPE_DEMO_PARSING_JOB.steps[2].status).toBe('current')
    expect(PROTOTYPE_DEMO_PARSING_JOB.steps[3].status).toBe('wait')
  })

  it('状态格式化工具函数准确映射样式类', () => {
    expect(formatKnowledgeStatusTag('DISABLED', true)).toEqual({ label: '已停用', tagClass: 'tag--gray' })
    expect(formatKnowledgeStatusTag('ENABLED', true)).toEqual({ label: '已生效', tagClass: 'tag--green' })
    expect(formatKnowledgeStatusTag('ENABLED', false)).toEqual({ label: '未生效', tagClass: 'tag--amber' })
  })
})
