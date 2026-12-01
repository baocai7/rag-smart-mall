import type { AdminRole } from '@/types/auth'

/** 商城保留平台管理页面的用户、配置、健康与审计模型；当前 API 门面转发到演示数据层。 */
export type PlatformUserStatus = 'ACTIVE' | 'DISABLED'

export type PlatformUser = {
  id: string
  account: string
  name: string
  roles: AdminRole[]
  status: PlatformUserStatus
  lastLoginAt: string | null
  updatedAt: string
  version: number
}

export type ConfigValueType = 'number' | 'boolean' | 'string' | 'secret'

export type ConfigItem = {
  key: string
  label: string
  group: string
  valueType: ConfigValueType
  value: string | number | boolean
  /** 仅标记该配置值的脱敏展示状态；是否返回明文由数据来源负责，类型无法保证。 */
  masked?: boolean
  description: string
  min?: number
  max?: number
  version: number
  updatedAt: string
}

export type HealthStatus = 'UP' | 'DEGRADED' | 'DOWN'

export type HealthComponent = {
  id: string
  name: string
  status: HealthStatus
  latencyMs: number
  detail: string
  checkedAt: string
}

export type FailedTask = {
  id: string
  type: string
  target: string
  error: string
  retries: number
  failedAt: string
}

export type QueueStat = {
  name: string
  pending: number
  failed: number
}

export type AuditAction =
  | 'LOGIN'
  | 'USER_DISABLE'
  | 'USER_ENABLE'
  | 'USER_RESET_CRED'
  | 'USER_ASSIGN_ROLE'
  | 'CONFIG_UPDATE'
  | 'CACHE_CLEAR'
  | 'TASK_RETRY'
  | 'INDEX_REBUILD'
  | 'EXPORT'

export type AuditLog = {
  id: string
  traceId: string
  actor: string
  action: AuditAction
  target: string
  summary: string
  before?: Record<string, unknown>
  after?: Record<string, unknown>
  createdAt: string
}

export type AuditQuery = {
  q?: string
  actor?: string
  action?: AuditAction | ''
  traceId?: string
  page?: number
  size?: number
}

export const ROLE_LABEL: Record<AdminRole, string> = {
  ADMIN: '平台管理员',
  OPS: '商品运营',
  WAREHOUSE: '仓储专员',
  CS: '客服专员',
}

export const HEALTH_LABEL: Record<HealthStatus, string> = {
  UP: '正常',
  DEGRADED: '降级',
  DOWN: '不可用',
}

export const AUDIT_ACTION_LABEL: Record<AuditAction, string> = {
  LOGIN: '登录',
  USER_DISABLE: '禁用用户',
  USER_ENABLE: '启用用户',
  USER_RESET_CRED: '重置凭证',
  USER_ASSIGN_ROLE: '分配角色',
  CONFIG_UPDATE: '更新配置',
  CACHE_CLEAR: '清缓存',
  TASK_RETRY: '重试任务',
  INDEX_REBUILD: '索引重建',
  EXPORT: '导出',
}
