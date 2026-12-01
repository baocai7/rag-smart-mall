import type { AuditEntryItem } from '@/api/admin-audit'

/**
 * 审计日志领域模型与格式化辅助工具（对照 mall-ui-prototype/admin/audit.html B25）。
 */

export const EXPORT_CONFIRM_STRING = 'EXPORT AUDIT LOGS'
export const MIN_EXPORT_REASON_LENGTH = 20
export const MAX_EXPORT_REASON_LENGTH = 500

export const AUDIT_ACTION_OPTIONS = [
  { label: '全部操作类型', value: '' },
  { label: '商品发布 (PRODUCT_PUBLISH)', value: 'PRODUCT_PUBLISH' },
  { label: '商品编辑 (PRODUCT_UPDATE)', value: 'PRODUCT_UPDATE' },
  { label: '商品下架 (PRODUCT_OFF_SHELF)', value: 'PRODUCT_OFF_SHELF' },
  { label: '上传知识 (KNOWLEDGE_UPLOAD)', value: 'KNOWLEDGE_UPLOAD' },
  { label: '知识回滚 (KNOWLEDGE_ROLLBACK)', value: 'KNOWLEDGE_ROLLBACK' },
  { label: '库存调整 (INVENTORY_ADJUST)', value: 'INVENTORY_ADJUST' },
  { label: '订单发货 (SHIPMENT_DISPATCH)', value: 'SHIPMENT_DISPATCH' },
  { label: '人工接管 (CS_TAKEOVER)', value: 'CS_TAKEOVER' },
  { label: 'MCP 工具调用 (MCP_TOOL_CALL)', value: 'MCP_TOOL_CALL' },
  { label: '配置变更 (SYS_CONFIG_UPDATE)', value: 'SYS_CONFIG_UPDATE' },
  { label: '索引重试 (INDEX_JOB_RETRY)', value: 'INDEX_JOB_RETRY' },
  { label: '重建索引 (INDEX_REBUILD)', value: 'INDEX_REBUILD' },
]

export const MASKING_POLICIES = [
  { label: '手机号/邮箱脱敏', value: 'PHONE_EMAIL' },
  { label: '全部脱敏', value: 'FULL' },
]

// 按浏览器本地时区展示月日时分；无效时间原样返回，不改变审计原始字段。
export function formatAuditTime(iso?: string | null): string {
  if (!iso) return '—'
  try {
    const d = new Date(iso)
    if (isNaN(d.getTime())) return iso
    const mm = String(d.getMonth() + 1).padStart(2, '0')
    const dd = String(d.getDate()).padStart(2, '0')
    const hh = String(d.getHours()).padStart(2, '0')
    const min = String(d.getMinutes()).padStart(2, '0')
    return `${mm}-${dd} ${hh}:${min}`
  } catch {
    return iso
  }
}

// 按角色返回固定展示称谓，其中人名是原型占位，不能作为真实操作员身份。
export function formatAuditActor(entry: Pick<AuditEntryItem, 'actorUserId' | 'actorRoleCode'>): string {
  if (!entry.actorUserId) {
    return '系统'
  }
  const role = (entry.actorRoleCode || '').toUpperCase()
  if (role.includes('ADMIN')) {
    return '管理员'
  }
  if (role.includes('CUSTOMER_SERVICE') || role.includes('CS')) {
    return `客服-小周`
  }
  if (role.includes('WAREHOUSE')) {
    return `仓储-老赵`
  }
  if (role.includes('CATALOG') || role.includes('OPERATOR')) {
    return `运营-小王`
  }
  return `用户 #${entry.actorUserId}`
}

// 按顺序匹配操作码片段；未知值保留原码，便于排查尚未映射的动作。
export function formatAuditAction(actionCode: string): string {
  const code = (actionCode || '').toUpperCase()
  const map: Record<string, string> = {
    PRODUCT_PUBLISH: '商品发布',
    PRODUCT_CREATE: '商品创建',
    PRODUCT_UPDATE: '商品更新',
    PRODUCT_OFF_SHELF: '商品下架',
    KNOWLEDGE_UPLOAD: '上传知识文档',
    KNOWLEDGE_ROLLBACK: '知识回滚',
    INVENTORY_ADJUST: '库存调整',
    SHIPMENT_DISPATCH: '订单发货',
    SHIPMENT_CONFIRM: '发货确认',
    CS_TAKEOVER: '人工接管会话',
    MCP_TOOL_CALL: 'MCP 工具调用',
    SYS_CONFIG_UPDATE: '发布系统配置',
    CONFIG_UPDATE: '配置变更',
    INDEX_JOB_RETRY: '索引作业重试',
    INDEX_REBUILD: '全量重建索引',
    AUDIT_EXPORT: '导出审计申请',
  }

  for (const [k, v] of Object.entries(map)) {
    if (code.includes(k)) return v
  }
  return actionCode || '—'
}

export function formatAuditTarget(targetType: string, targetId: string): string {
  if (!targetType && !targetId) return '—'
  if (!targetId) return targetType
  return `${targetType} #${targetId}`
}

export function shortTraceId(traceId?: string | null): string {
  if (!traceId) return '—'
  if (traceId.length > 10) {
    return `tr-…${traceId.slice(-4)}`
  }
  return traceId
}

// 仅校验去空白后的理由长度与精确确认短语；权限、脱敏和受理仍由后端负责。
export function validateExportRequest(reason: string, confirmText: string): { valid: boolean; error?: string } {
  const trimmed = reason.trim()
  if (trimmed.length < MIN_EXPORT_REASON_LENGTH) {
    return { valid: false, error: `导出理由至少需 ${MIN_EXPORT_REASON_LENGTH} 字（当前 ${trimmed.length} 字）` }
  }
  if (trimmed.length > MAX_EXPORT_REASON_LENGTH) {
    return { valid: false, error: `导出理由最多支持 ${MAX_EXPORT_REASON_LENGTH} 字（当前 ${trimmed.length} 字）` }
  }
  if (confirmText.trim() !== EXPORT_CONFIRM_STRING) {
    return { valid: false, error: `确认文本必须精确输入：${EXPORT_CONFIRM_STRING}` }
  }
  return { valid: true }
}
