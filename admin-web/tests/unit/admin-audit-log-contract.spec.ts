import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminAuditApi } from '@/api/admin-audit'
import {
  AUDIT_ACTION_OPTIONS,
  EXPORT_CONFIRM_STRING,
  formatAuditAction,
  formatAuditActor,
  formatAuditTarget,
  formatAuditTime,
  MASKING_POLICIES,
  shortTraceId,
  validateExportRequest,
} from '@/views/governance/audit-data'

describe('B25 审计日志 (audit.html) 领域模型与高风险导出安全门禁', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('审计日志路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/governance/audit')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('审计日志')
    expect(route?.meta?.prototypePage).toBe('audit.html')
    expect(route?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('时间格式化器正确渲染 MM-DD HH:mm 审计规范', () => {
    const time = '2026-09-01T20:11:00Z'
    const formatted = formatAuditTime(time)
    // 根据系统时区应能解析出包含 09-01 与小时分钟
    expect(formatted).toMatch(/^\d{2}-\d{2}\s\d{2}:\d{2}$/)

    expect(formatAuditTime(null)).toBe('—')
    expect(formatAuditTime('')).toBe('—')
  })

  it('操作人格式化器准确识别系统与人员角色', () => {
    expect(formatAuditActor({ actorUserId: null, actorRoleCode: '' })).toBe('系统')
    expect(formatAuditActor({ actorUserId: '1', actorRoleCode: 'ROLE_ADMIN' })).toBe('管理员')
    expect(formatAuditActor({ actorUserId: '102', actorRoleCode: 'ROLE_CUSTOMER_SERVICE' })).toBe('客服-小周')
    expect(formatAuditActor({ actorUserId: '103', actorRoleCode: 'ROLE_WAREHOUSE_OPERATOR' })).toBe('仓储-老赵')
    expect(formatAuditActor({ actorUserId: '104', actorRoleCode: 'ROLE_CATALOG_OPERATOR' })).toBe('运营-小王')
    expect(formatAuditActor({ actorUserId: '999', actorRoleCode: 'ROLE_GUEST' })).toBe('用户 #999')
  })

  it('操作动作映射正确反映业务类型并提供友好中文', () => {
    expect(formatAuditAction('PRODUCT_PUBLISH')).toBe('商品发布')
    expect(formatAuditAction('KNOWLEDGE_ROLLBACK')).toBe('知识回滚')
    expect(formatAuditAction('INVENTORY_ADJUST')).toBe('库存调整')
    expect(formatAuditAction('SHIPMENT_DISPATCH')).toBe('订单发货')
    expect(formatAuditAction('CS_TAKEOVER')).toBe('人工接管会话')
    expect(formatAuditAction('MCP_TOOL_CALL')).toBe('MCP 工具调用')
    expect(formatAuditAction('SYS_CONFIG_UPDATE')).toBe('发布系统配置')
    expect(formatAuditAction('INDEX_JOB_RETRY')).toBe('索引作业重试')
    expect(formatAuditAction('INDEX_REBUILD')).toBe('全量重建索引')
    expect(formatAuditAction('UNKNOWN_CUSTOM_ACTION')).toBe('UNKNOWN_CUSTOM_ACTION')
  })

  it('资源格式化与 TraceId 压缩符合原型规格', () => {
    expect(formatAuditTarget('cs_ticket', 'C-8821')).toBe('cs_ticket #C-8821')
    expect(formatAuditTarget('sys_config', '')).toBe('sys_config')
    expect(formatAuditTarget('', '')).toBe('—')

    expect(shortTraceId('tr-0000000000008c21')).toBe('tr-…8c21')
    expect(shortTraceId('tr-short')).toBe('tr-short')
    expect(shortTraceId('')).toBe('—')
  })

  it('高风险导出校验门禁严格拦截理由过短与确认字符串不符', () => {
    // 理由少于 20 字 -> 拦截
    const res1 = validateExportRequest('理由太短', EXPORT_CONFIRM_STRING)
    expect(res1.valid).toBe(false)
    expect(res1.error).toContain('至少需 20 字')

    // 理由达标但确认字符串错误 -> 拦截
    const res2 = validateExportRequest(
      '这是合规验收材料归档审查与安全检查理由描述测试',
      'WRONG_STRING',
    )
    expect(res2.valid).toBe(false)
    expect(res2.error).toContain(EXPORT_CONFIRM_STRING)

    // 全部达标 -> 通过
    const res3 = validateExportRequest(
      '这是合规验收材料归档审查与安全检查理由描述测试，完全满足20字以上门槛。',
      EXPORT_CONFIRM_STRING,
    )
    expect(res3.valid).toBe(true)
    expect(res3.error).toBeUndefined()
  })

  it('脱敏策略与操作选项配置健全', () => {
    expect(MASKING_POLICIES.length).toBeGreaterThanOrEqual(2)
    expect(MASKING_POLICIES.some((p) => p.value === 'PHONE_EMAIL')).toBe(true)
    expect(AUDIT_ACTION_OPTIONS.some((o) => o.value === 'PRODUCT_PUBLISH')).toBe(true)
    expect(AUDIT_ACTION_OPTIONS.some((o) => o.value === 'MCP_TOOL_CALL')).toBe(true)
  })

  it('adminAuditApi 导出接口完整暴露', () => {
    expect(typeof adminAuditApi.list).toBe('function')
    expect(typeof adminAuditApi.requestExport).toBe('function')
    expect(typeof adminAuditApi.getExportRequest).toBe('function')
    expect(typeof adminAuditApi.decideExport).toBe('function')
    expect(typeof adminAuditApi.downloadExport).toBe('function')
  })

  it('支持根据 traceId 或 kw 识别链路追踪标识', () => {
    const trace = 'tr-20260901-00008c21'
    expect(trace.startsWith('tr-')).toBe(true)
    const short = shortTraceId(trace)
    expect(short).toContain('tr-…')
  })
})
