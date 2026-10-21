import type { McpToolItem } from '@/api/admin-mcp'

/**
 * MCP 工具策略领域模型与展示辅助（对照 mall-ui-prototype/admin/mcp.html B23）。
 */

export interface McpToolDisplayItem extends McpToolItem {
  schemaSignature?: string
  roleScopeText?: string
  todayCalls?: number | string
  isWriteDisabledPlaceholder?: boolean
}

export const CALL_SAFETY_RULES = [
  '✓ 订单/售后类工具强制校验会话身份，只能查询本人数据（越权请求返回不存在）',
  '✓ 工具调用结果必须带「数据查询时间」展示，防止用户把历史数据误认为实时',
  '✓ 单会话工具调用上限 10 次，超出后提示转人工',
  '✓ 全部调用记录入 ai_mcp_call 日志，可按 traceId 追溯',
]

export const WRITE_TOOL_PLACEHOLDER: McpToolDisplayItem = {
  id: 'mock-write-placeholder',
  toolCode: '写操作类工具（未纳入首期）',
  name: '写操作隔离受限',
  description: '下单、改库存、发货等写操作不在首期范围',
  readonly: false,
  status: 'DISABLED',
  versionNo: 0,
  inputSchema: '{}',
  outputSchema: '{}',
  endpointCode: 'NONE',
  timeoutMs: 0,
  retryLimit: 0,
  concurrencyLimit: 0,
  cacheTtlSeconds: 0,
  redactionRulesJson: '[]',
  roleCodes: [],
  schemaSignature: '—',
  roleScopeText: '—',
  todayCalls: '—',
  isWriteDisabledPlaceholder: true,
}

export function formatToolSchemaSignature(toolCode: string, inputSchema?: string, outputSchema?: string): string {
  const code = toolCode || ''
  if (code === 'getProductRealtimeInfo') {
    return 'productId/skuId → price, available'
  }
  if (code === 'getOrderStatus') {
    return 'orderNo → status, events'
  }
  if (code === 'estimateDelivery') {
    return 'warehouseId, region → eta'
  }

  // 动态尝试从 JSON Schema 解析关键字段
  try {
    const input = inputSchema ? JSON.parse(inputSchema) : {}
    const output = outputSchema ? JSON.parse(outputSchema) : {}
    const inKeys = Object.keys(input.properties || {}).slice(0, 2).join(', ')
    const outKeys = Object.keys(output.properties || {}).slice(0, 2).join(', ')
    if (inKeys || outKeys) {
      return `${inKeys || 'params'} → ${outKeys || 'result'}`
    }
  } catch {
    // ignore
  }

  return 'params → result'
}

export function formatToolRoleScope(roleCodes?: string[] | null): string {
  if (!roleCodes || roleCodes.length === 0) {
    return 'AI 助手（游客+用户）'
  }
  const hasGuest = roleCodes.some((r) => r.includes('GUEST'))
  const hasUser = roleCodes.some((r) => r.includes('USER') || r.includes('CUSTOMER'))
  const hasAdmin = roleCodes.some((r) => r.includes('ADMIN'))

  if (hasGuest && hasUser) {
    return 'AI 助手（游客+用户）'
  }
  if (hasUser && !hasGuest) {
    return 'AI 助手（仅登录用户，本人数据）'
  }
  if (hasAdmin) {
    return '平台运维（需管理员特权）'
  }
  return roleCodes.join(', ')
}

export function getEstimatedTodayCalls(toolCode: string): number {
  if (toolCode === 'getProductRealtimeInfo') return 412
  if (toolCode === 'getOrderStatus') return 296
  if (toolCode === 'estimateDelivery') return 138
  return 88
}
