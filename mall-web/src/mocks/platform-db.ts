/** 平台管理本地演示库，用户、角色、配置、健康与审计都保存在 localStorage；不连接真实权限、配置、缓存或监控服务。 */
import type { AdminRole } from '@/types/auth'
import type {
  AuditLog,
  AuditQuery,
  ConfigItem,
  FailedTask,
  HealthComponent,
  HealthStatus,
  PlatformUser,
  QueueStat,
} from '@/types/platform'
import type { PageResult } from '@/types/catalog'
import { delay } from '@/api/http'

const STORAGE_KEY = 'zg_admin_platform_v1'

type DbState = {
  users: PlatformUser[]
  configs: ConfigItem[]
  health: HealthComponent[]
  queues: QueueStat[]
  failedTasks: FailedTask[]
  audits: AuditLog[]
}

function uid(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`
}

function now() {
  return new Date().toISOString()
}

function seed(): DbState {
  const t = Date.now()
  const users: PlatformUser[] = [
    {
      id: 'u_admin',
      account: 'admin',
      name: '平台管理员',
      roles: ['ADMIN'],
      status: 'ACTIVE',
      lastLoginAt: new Date(t - 3600_000).toISOString(),
      updatedAt: new Date(t - 86400_000).toISOString(),
      version: 1,
    },
    {
      id: 'u_ops',
      account: 'ops',
      name: '商品运营',
      roles: ['OPS'],
      status: 'ACTIVE',
      lastLoginAt: new Date(t - 7200_000).toISOString(),
      updatedAt: new Date(t - 172800_000).toISOString(),
      version: 1,
    },
    {
      id: 'u_wh',
      account: 'warehouse',
      name: '仓储专员',
      roles: ['WAREHOUSE'],
      status: 'ACTIVE',
      lastLoginAt: new Date(t - 10800_000).toISOString(),
      updatedAt: new Date(t - 259200_000).toISOString(),
      version: 1,
    },
    {
      id: 'u_cs',
      account: 'cs',
      name: '客服专员',
      roles: ['CS'],
      status: 'ACTIVE',
      lastLoginAt: new Date(t - 1800_000).toISOString(),
      updatedAt: new Date(t - 86400_000).toISOString(),
      version: 1,
    },
    {
      id: 'u_super',
      account: 'super',
      name: '全能演示',
      roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'],
      status: 'ACTIVE',
      lastLoginAt: new Date(t - 600_000).toISOString(),
      updatedAt: new Date(t - 43200_000).toISOString(),
      version: 2,
    },
    {
      id: 'u_guest_ops',
      account: 'ops_temp',
      name: '临时运营（可禁用演示）',
      roles: ['OPS'],
      status: 'ACTIVE',
      lastLoginAt: null,
      updatedAt: new Date(t - 3600_000).toISOString(),
      version: 1,
    },
  ]

  const configs: ConfigItem[] = [
    {
      key: 'page.size.max',
      label: '分页上限',
      group: '接口',
      valueType: 'number',
      value: 50,
      description: '列表接口单页最大条数',
      min: 10,
      max: 200,
      version: 1,
      updatedAt: new Date(t - 86400_000).toISOString(),
    },
    {
      key: 'rate.limit.rpm',
      label: '全局限流 RPM',
      group: '接口',
      valueType: 'number',
      value: 120,
      description: '每用户每分钟请求上限',
      min: 30,
      max: 1000,
      version: 1,
      updatedAt: new Date(t - 86400_000).toISOString(),
    },
    {
      key: 'rag.similarity.threshold',
      label: '相似度阈值',
      group: 'RAG',
      valueType: 'number',
      value: 0.62,
      description: '低于阈值不作为引用候选',
      min: 0.1,
      max: 0.99,
      version: 3,
      updatedAt: new Date(t - 43200_000).toISOString(),
    },
    {
      key: 'rag.topk',
      label: '检索 topK',
      group: 'RAG',
      valueType: 'number',
      value: 5,
      description: '单次检索返回候选数',
      min: 1,
      max: 20,
      version: 2,
      updatedAt: new Date(t - 43200_000).toISOString(),
    },
    {
      key: 'sse.timeout.ms',
      label: 'SSE 超时 (ms)',
      group: 'AI',
      valueType: 'number',
      value: 45000,
      description: '助手流式响应硬超时',
      min: 5000,
      max: 120000,
      version: 1,
      updatedAt: new Date(t - 86400_000).toISOString(),
    },
    {
      key: 'feature.assistant.enabled',
      label: '助手总开关',
      group: '功能开关',
      valueType: 'boolean',
      value: true,
      description: '关闭后前台隐藏助手入口',
      version: 1,
      updatedAt: new Date(t - 172800_000).toISOString(),
    },
    {
      key: 'feature.mcp.tools.enabled',
      label: 'MCP 工具开关',
      group: '功能开关',
      valueType: 'boolean',
      value: true,
      description: '关闭后仅知识检索回答',
      version: 1,
      updatedAt: new Date(t - 172800_000).toISOString(),
    },
    {
      key: 'llm.api.secret',
      label: '模型 API 密钥',
      group: '敏感',
      valueType: 'secret',
      value: '',
      masked: true,
      description: '仅可覆盖写入，从不回显明文',
      version: 1,
      updatedAt: new Date(t - 259200_000).toISOString(),
    },
  ]

  const health: HealthComponent[] = [
    {
      id: 'mysql',
      name: 'MySQL',
      status: 'UP',
      latencyMs: 12,
      detail: '主库可读写',
      checkedAt: now(),
    },
    {
      id: 'redis',
      name: 'Redis',
      status: 'UP',
      latencyMs: 3,
      detail: '缓存与会话',
      checkedAt: now(),
    },
    {
      id: 'es',
      name: 'Elasticsearch',
      status: 'DEGRADED',
      latencyMs: 180,
      detail: '集群黄灯，副本同步滞后',
      checkedAt: now(),
    },
    {
      id: 'minio',
      name: 'MinIO',
      status: 'UP',
      latencyMs: 28,
      detail: '对象存储可用',
      checkedAt: now(),
    },
    {
      id: 'model-api',
      name: 'Model API',
      status: 'UP',
      latencyMs: 95,
      detail: '外部 chat/embed API 可用',
      checkedAt: now(),
    },
    {
      id: 'mcp',
      name: 'MCP Gateway',
      status: 'DEGRADED',
      latencyMs: 320,
      detail: '库存工具偶发超时',
      checkedAt: now(),
    },
  ]

  const queues: QueueStat[] = [
    { name: 'index-outbox', pending: 3, failed: 1 },
    { name: 'kb-parse', pending: 0, failed: 0 },
    { name: 'faq-index', pending: 1, failed: 0 },
  ]

  const failedTasks: FailedTask[] = [
    {
      id: 'task_f1',
      type: 'PRODUCT_INDEX',
      target: 'p_1003',
      error: 'ES bulk rejected: circuit_breaking_exception',
      retries: 2,
      failedAt: new Date(t - 5400_000).toISOString(),
    },
    {
      id: 'task_f2',
      type: 'KB_EMBED',
      target: 'src_policy_01',
      error: 'embedding timeout after 8s',
      retries: 1,
      failedAt: new Date(t - 9000_000).toISOString(),
    },
  ]

  const audits: AuditLog[] = [
    {
      id: 'aud_001',
      traceId: 'trc_login_admin',
      actor: 'admin',
      action: 'LOGIN',
      target: 'admin',
      summary: '后台登录成功',
      createdAt: new Date(t - 3600_000).toISOString(),
    },
    {
      id: 'aud_002',
      traceId: 'trc_cfg_rag',
      actor: 'admin',
      action: 'CONFIG_UPDATE',
      target: 'rag.similarity.threshold',
      summary: '更新相似度阈值',
      before: { value: 0.58 },
      after: { value: 0.62 },
      createdAt: new Date(t - 43200_000).toISOString(),
    },
    {
      id: 'aud_003',
      traceId: 'trc_idx_full',
      actor: 'super',
      action: 'INDEX_REBUILD',
      target: 'catalog:*',
      summary: '触发全量索引重建（确认文案校验通过）',
      createdAt: new Date(t - 86400_000).toISOString(),
    },
    {
      id: 'aud_004',
      traceId: 'trc_export_1',
      actor: 'ops',
      action: 'EXPORT',
      target: 'orders:2026-08',
      summary: '导出订单报表（字段已脱敏）',
      before: { columns: ['orderId', 'userMask', 'amount'] },
      after: { rows: 128 },
      createdAt: new Date(t - 172800_000).toISOString(),
    },
  ]

  return { users, configs, health, queues, failedTasks, audits }
}

/** 每次调用读取本地状态，缺失或 JSON 解析失败时播种并保存；不进行完整结构校验。 */
function load(): DbState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) return JSON.parse(raw) as DbState
  } catch {
    /* ignore */
  }
  const s = seed()
  save(s)
  return s
}

function save(state: DbState) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
}

/** 向本地审计头部插入一条合成 ID/traceId 的记录，最多保留 200 条，不是不可篡改审计日志。 */
function appendAudit(
  state: DbState,
  partial: Omit<AuditLog, 'id' | 'createdAt' | 'traceId'> & { traceId?: string },
) {
  state.audits.unshift({
    id: uid('aud'),
    traceId: partial.traceId || uid('trc'),
    actor: partial.actor,
    action: partial.action,
    target: partial.target,
    summary: partial.summary,
    before: partial.before,
    after: partial.after,
    createdAt: now(),
  })
  if (state.audits.length > 200) state.audits.length = 200
}

function countActiveAdmins(users: PlatformUser[]) {
  return users.filter((u) => u.status === 'ACTIVE' && u.roles.includes('ADMIN')).length
}

/** 返回敏感配置时清空值并标记 masked；原始值仍在本地存储中，此遮蔽不等于加密存储。 */
function publicConfig(item: ConfigItem): ConfigItem {
  if (item.valueType !== 'secret') return { ...item }
  return {
    ...item,
    value: '',
    masked: true,
  }
}

export async function listPlatformUsers(q = ''): Promise<PlatformUser[]> {
  await delay(180)
  const state = load()
  const kw = q.trim().toLowerCase()
  return state.users
    .filter((u) => {
      if (!kw) return true
      return (
        u.account.includes(kw) ||
        u.name.toLowerCase().includes(kw) ||
        u.roles.some((r) => r.toLowerCase().includes(kw))
      )
    })
    .map((u) => ({ ...u, roles: [...u.roles] }))
}

/** 本地切换用户状态并记审计；停用管理员前检查活跃管理员数量，不操作真实登录会话。 */
export async function setUserStatus(
  id: string,
  status: PlatformUser['status'],
  actor = 'admin',
): Promise<PlatformUser> {
  await delay(220)
  const state = load()
  const user = state.users.find((u) => u.id === id)
  if (!user) throw new Error('用户不存在')
  if (status === 'DISABLED' && user.roles.includes('ADMIN') && countActiveAdmins(state.users) <= 1) {
    throw new Error('不能禁用最后一位活跃管理员')
  }
  const before = { status: user.status }
  user.status = status
  user.version += 1
  user.updatedAt = now()
  appendAudit(state, {
    actor,
    action: status === 'DISABLED' ? 'USER_DISABLE' : 'USER_ENABLE',
    target: user.account,
    summary: `${status === 'DISABLED' ? '禁用' : '启用'}用户 ${user.account}`,
    before,
    after: { status },
  })
  save(state)
  return { ...user, roles: [...user.roles] }
}

/** 合成一次返回的临时字符串，提升版本并记审计；不把它写入密码字段，也不变更实际登录校验。 */
export async function resetUserCredential(
  id: string,
  actor = 'admin',
): Promise<{ tempPassword: string }> {
  await delay(240)
  const state = load()
  const user = state.users.find((u) => u.id === id)
  if (!user) throw new Error('用户不存在')
  const tempPassword = `Tmp_${Math.random().toString(36).slice(2, 8)}!`
  user.version += 1
  user.updatedAt = now()
  appendAudit(state, {
    actor,
    action: 'USER_RESET_CRED',
    target: user.account,
    summary: `重置 ${user.account} 登录凭证（明文仅本次返回）`,
    after: { credentialReset: true },
  })
  save(state)
  return { tempPassword }
}

/** 检查期望版本、非空角色和最后一位活跃管理员约束，再去重保存本地角色与审计。 */
export async function assignUserRoles(
  id: string,
  roles: AdminRole[],
  expectedVersion: number,
  actor = 'admin',
): Promise<PlatformUser> {
  await delay(240)
  const state = load()
  const user = state.users.find((u) => u.id === id)
  if (!user) throw new Error('用户不存在')
  if (user.version !== expectedVersion) {
    throw new Error('版本冲突：用户已被他人修改，请刷新后重试')
  }
  if (!roles.length) throw new Error('至少保留一个角色')
  const beforeRoles = [...user.roles]
  const next = [...new Set(roles)]
  const removingAdmin = beforeRoles.includes('ADMIN') && !next.includes('ADMIN')
  if (removingAdmin && user.status === 'ACTIVE' && countActiveAdmins(state.users) <= 1) {
    throw new Error('不能移除最后一位活跃管理员的 ADMIN 角色')
  }
  user.roles = next
  user.version += 1
  user.updatedAt = now()
  appendAudit(state, {
    actor,
    action: 'USER_ASSIGN_ROLE',
    target: user.account,
    summary: `更新 ${user.account} 角色`,
    before: { roles: beforeRoles },
    after: { roles: next },
  })
  save(state)
  return { ...user, roles: [...user.roles] }
}

export async function listConfigs(): Promise<ConfigItem[]> {
  await delay(160)
  return load().configs.map(publicConfig)
}

/** 按配置类型转换并校验值，检查版本后递增；敏感项只在返回值和审计中遮蔽，本地仍保存输入原文。 */
export async function updateConfig(
  key: string,
  value: string | number | boolean,
  expectedVersion: number,
  actor = 'admin',
): Promise<ConfigItem> {
  await delay(220)
  const state = load()
  const item = state.configs.find((c) => c.key === key)
  if (!item) throw new Error('配置项不存在')
  if (item.version !== expectedVersion) {
    throw new Error('版本冲突：配置已被他人修改，请刷新后重试')
  }

  if (item.valueType === 'number') {
    const n = Number(value)
    if (Number.isNaN(n)) throw new Error('请输入有效数字')
    if (item.min != null && n < item.min) throw new Error(`不能小于 ${item.min}`)
    if (item.max != null && n > item.max) throw new Error(`不能大于 ${item.max}`)
    const before = { value: item.value }
    item.value = n
    item.version += 1
    item.updatedAt = now()
    appendAudit(state, {
      actor,
      action: 'CONFIG_UPDATE',
      target: key,
      summary: `更新 ${item.label}`,
      before,
      after: { value: n },
    })
  } else if (item.valueType === 'boolean') {
    const before = { value: item.value }
    item.value = Boolean(value)
    item.version += 1
    item.updatedAt = now()
    appendAudit(state, {
      actor,
      action: 'CONFIG_UPDATE',
      target: key,
      summary: `更新 ${item.label}`,
      before,
      after: { value: item.value },
    })
  } else if (item.valueType === 'secret') {
    const raw = String(value).trim()
    if (!raw) throw new Error('密钥不能为空')
    item.value = raw
    item.masked = true
    item.version += 1
    item.updatedAt = now()
    appendAudit(state, {
      actor,
      action: 'CONFIG_UPDATE',
      target: key,
      summary: `覆盖敏感配置 ${item.label}`,
      before: { value: '***' },
      after: { value: '***' },
    })
  } else {
    const before = { value: item.value }
    item.value = String(value)
    item.version += 1
    item.updatedAt = now()
    appendAudit(state, {
      actor,
      action: 'CONFIG_UPDATE',
      target: key,
      summary: `更新 ${item.label}`,
      before,
      after: { value: item.value },
    })
  }

  save(state)
  return publicConfig(item)
}

/** 对延迟和时间戳增加随机变化；MCP 的随机状态索引当前只会取到 UP，不执行探活请求。 */
function jitterHealth(components: HealthComponent[]) {
  const statuses: HealthStatus[] = ['UP', 'UP', 'UP', 'DEGRADED', 'DOWN']
  for (const c of components) {
    // keep mostly stable; slight latency jitter
    c.latencyMs = Math.max(1, Math.round(c.latencyMs * (0.85 + Math.random() * 0.3)))
    c.checkedAt = now()
    if (c.id === 'mcp' && Math.random() < 0.15) {
      c.status = statuses[Math.floor(Math.random() * 3)] as HealthStatus
      c.detail = c.status === 'UP' ? '工具网关恢复' : '库存工具偶发超时'
    }
  }
}

/** 更新演示健康抖动后返回浅拷贝快照；这些指标不能作为实际系统可用性证据。 */
export async function getHealthSnapshot(): Promise<{
  components: HealthComponent[]
  queues: QueueStat[]
  failedTasks: FailedTask[]
}> {
  await delay(140)
  const state = load()
  jitterHealth(state.health)
  save(state)
  return {
    components: state.health.map((c) => ({ ...c })),
    queues: state.queues.map((q) => ({ ...q })),
    failedTasks: state.failedTasks.map((t) => ({ ...t })),
  }
}

/** 只移除本地失败项、减少一个队列失败计数并记审计；没有重新入队或执行真实任务。 */
export async function retryFailedTask(id: string, actor = 'admin'): Promise<void> {
  await delay(280)
  const state = load()
  const idx = state.failedTasks.findIndex((t) => t.id === id)
  if (idx < 0) throw new Error('任务不存在或已处理')
  const task = state.failedTasks[idx]!
  state.failedTasks.splice(idx, 1)
  const q = state.queues.find((x) => x.name.includes('index') || x.failed > 0)
  if (q && q.failed > 0) q.failed -= 1
  appendAudit(state, {
    actor,
    action: 'TASK_RETRY',
    target: task.id,
    summary: `重试失败任务 ${task.type} → ${task.target}`,
    after: { type: task.type, target: task.target },
  })
  save(state)
}

/** 仅追加一条本地清缓存审计；没有清理缓存键或调用服务端接口。 */
export async function clearPlatformCache(actor = 'admin'): Promise<void> {
  await delay(320)
  const state = load()
  appendAudit(state, {
    actor,
    action: 'CACHE_CLEAR',
    target: 'cache:*',
    summary: '清理平台缓存（配置/RBAC/检索短 TTL）',
  })
  save(state)
}

/** 对本地有限审计记录筛选分页，复制差异对象后返回；不补查其它服务日志。 */
export async function listAuditLogs(query: AuditQuery = {}): Promise<PageResult<AuditLog>> {
  await delay(180)
  const state = load()
  const page = query.page && query.page > 0 ? query.page : 1
  const size = query.size && query.size > 0 ? query.size : 10
  const kw = (query.q || '').trim().toLowerCase()
  const filtered = state.audits.filter((a) => {
    if (query.actor && a.actor !== query.actor) return false
    if (query.action && a.action !== query.action) return false
    if (query.traceId && !a.traceId.includes(query.traceId.trim())) return false
    if (!kw) return true
    return (
      a.summary.toLowerCase().includes(kw) ||
      a.target.toLowerCase().includes(kw) ||
      a.actor.toLowerCase().includes(kw) ||
      a.traceId.toLowerCase().includes(kw)
    )
  })
  const start = (page - 1) * size
  return {
    items: filtered.slice(start, start + size).map((a) => ({
      ...a,
      before: a.before ? { ...a.before } : undefined,
      after: a.after ? { ...a.after } : undefined,
    })),
    total: filtered.length,
    page,
    size,
  }
}

export function resetPlatformDemo() {
  localStorage.removeItem(STORAGE_KEY)
}
