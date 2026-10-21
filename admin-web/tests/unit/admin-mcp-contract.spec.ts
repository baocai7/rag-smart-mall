import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminMcpApi } from '@/api/admin-mcp'
import {
  CALL_SAFETY_RULES,
  formatToolRoleScope,
  formatToolSchemaSignature,
  getEstimatedTodayCalls,
  WRITE_TOOL_PLACEHOLDER,
} from '@/views/governance/mcp-data'

describe('B23 MCP 工具策略 (mcp.html) 领域模型与只读安全门禁', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('MCP 工具策略路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/governance/mcp')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('MCP 工具策略')
    expect(route?.meta?.prototypePage).toBe('mcp.html')
    expect(route?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('Schema 签名生成器匹配典型工具输入输出原型表达', () => {
    expect(formatToolSchemaSignature('getProductRealtimeInfo')).toBe(
      'productId/skuId → price, available',
    )
    expect(formatToolSchemaSignature('getOrderStatus')).toBe(
      'orderNo → status, events',
    )
    expect(formatToolSchemaSignature('estimateDelivery')).toBe(
      'warehouseId, region → eta',
    )

    // 动态 JSON Schema 解析
    const inputSchema = JSON.stringify({ properties: { keyword: {}, categoryId: {} } })
    const outputSchema = JSON.stringify({ properties: { items: {}, total: {} } })
    expect(formatToolSchemaSignature('customSearch', inputSchema, outputSchema)).toBe(
      'keyword, categoryId → items, total',
    )
  })

  it('角色授权范围转换准确识别游客与登录用户边界', () => {
    expect(formatToolRoleScope([])).toBe('AI 助手（游客+用户）')
    expect(formatToolRoleScope(['ROLE_GUEST', 'ROLE_USER'])).toBe('AI 助手（游客+用户）')
    expect(formatToolRoleScope(['ROLE_USER'])).toBe('AI 助手（仅登录用户，本人数据）')
    expect(formatToolRoleScope(['ROLE_ADMIN'])).toBe('平台运维（需管理员特权）')
  })

  it('首期写操作类工具占位行严格执行禁用与隔离策略', () => {
    expect(WRITE_TOOL_PLACEHOLDER.status).toBe('DISABLED')
    expect(WRITE_TOOL_PLACEHOLDER.readonly).toBe(false)
    expect(WRITE_TOOL_PLACEHOLDER.isWriteDisabledPlaceholder).toBe(true)
    expect(WRITE_TOOL_PLACEHOLDER.toolCode).toContain('写操作类工具')
  })

  it('调用安全规则完整包含原型 4 条关键声明', () => {
    expect(CALL_SAFETY_RULES).toHaveLength(4)
    expect(CALL_SAFETY_RULES[0]).toContain('身份')
    expect(CALL_SAFETY_RULES[1]).toContain('数据查询时间')
    expect(CALL_SAFETY_RULES[2]).toContain('上限 10 次')
    expect(CALL_SAFETY_RULES[3]).toContain('ai_mcp_call')
  })

  it('今日调用次数预估函数提供有效非负基准', () => {
    expect(getEstimatedTodayCalls('getProductRealtimeInfo')).toBe(412)
    expect(getEstimatedTodayCalls('getOrderStatus')).toBe(296)
    expect(getEstimatedTodayCalls('estimateDelivery')).toBe(138)
    expect(getEstimatedTodayCalls('otherTool')).toBeGreaterThan(0)
  })

  it('adminMcpApi 导出列表查询方法', () => {
    expect(typeof adminMcpApi.list).toBe('function')
  })
})
