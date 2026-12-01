/**
 * 平台参数的页面定义、响应解码与发布请求。
 * container 只用于适配响应层级；publish 按字段白名单生成扁平请求体，不直接修改浏览器主题设置。
 */
import apiClient from './apiClient'
import { unwrapEnvelope } from './envelope'

export type SettingValue = number | boolean | string
export interface SettingField {
  key: string
  label: string
  min?: number
  max?: number
  boolean?: boolean
  decimal?: boolean
}
export interface SettingDefinition {
  key: string
  title: string
  endpoint: string
  container: 'limits' | 'flags' | 'duration'
  description: string
  fields: readonly SettingField[]
}
/** 页面可编辑字段的本地定义；范围用于前置提示，实际生效值与约束仍以服务端为准。 */
export const PLATFORM_SETTINGS: readonly SettingDefinition[] = [
  {
    key: 'entries', title: 'AI 入口', endpoint: '/admin/platform/assistant-entry-settings', container: 'flags',
    description: '作用于新问答和导购请求。已接受的流与所属会话历史按原规则处理。',
    fields: [{ key: 'aiChat', label: 'AI 问答', boolean: true }, { key: 'aiGuide', label: 'AI 导购', boolean: true }, { key: 'guestAiChat', label: '游客 AI 问答', boolean: true }],
  },
  {
    key: 'budget', title: '每日模型调用上限', endpoint: '/admin/platform/model-call-budget-settings', container: 'limits',
    description: '分别限制 Chat 和 Embedding 调用尝试，包含重试。设为 0 会阻止新调用。',
    fields: [{ key: 'chatCalls', label: 'Chat 调用次数 / 日', min: 0, max: 1000000 }, { key: 'embeddingCalls', label: 'Embedding 调用次数 / 日', min: 0, max: 1000000 }],
  },
  {
    key: 'rates', title: '小时请求限流', endpoint: '/admin/platform/assistant-request-rate-settings', container: 'limits',
    description: '游客与登录用户分别计数，登录用户上限须高于游客上限。',
    fields: [{ key: 'guestRequestsPerHour', label: '游客请求 / 小时', min: 1, max: 10000 }, { key: 'userRequestsPerHour', label: '登录用户请求 / 小时', min: 2, max: 100000 }],
  },
  {
    key: 'timeout', title: 'Chat 请求超时', endpoint: '/admin/platform/chat-timeout-settings', container: 'duration',
    description: '设置新 Chat 请求的超时时间，单位为秒。当前部署默认值也会显示在输入框中。',
    fields: [{ key: 'requestTimeoutSeconds', label: '请求超时 / 秒', min: 3, max: 60 }],
  },
  {
    key: 'citations', title: '回答引用上限', endpoint: '/admin/platform/answer-citation-settings', container: 'limits',
    description: '限制每次回答可返回的引用数量。',
    fields: [{ key: 'maxCitations', label: '最大引用数', min: 1, max: 10 }],
  },
  {
    key: 'retention', title: '订单支付保留时长', endpoint: '/admin/platform/order-payment-retention-settings', container: 'limits',
    description: '新值影响下一轮扫描中的全部待支付订单，包含已创建的待支付订单。缩短时长可能使旧订单进入取消处理。',
    fields: [{ key: 'orderRetentionMinutes', label: '保留时长 / 分钟', min: 5, max: 120 }],
  },
  {
    key: 'retrieval', title: '知识检索参数', endpoint: '/admin/platform/knowledge-retrieval-settings', container: 'limits',
    description: '设置相似度阈值及两路检索的候选上限。',
    fields: [{ key: 'similarityThreshold', label: '相似度阈值', min: 0, max: 1, decimal: true }, { key: 'bm25TopK', label: 'BM25 Top K', min: 1, max: 10 }, { key: 'knnTopK', label: 'kNN Top K', min: 1, max: 10 }],
  },
]
export interface EffectiveSetting {
  version: number
  source: string
  effectiveAt: string | null
  values: Record<string, SettingValue>
}
export interface SettingSnapshot {
  effective: EffectiveSetting
  history: Array<EffectiveSetting & { status: string }>
}
/** 拒绝空值、数组与非对象，避免把响应格式错误当成可发布配置。 */
function object(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('配置响应格式异常，请重新读取')
  return value as Record<string, unknown>
}
/** 只接受正值 PT 时/分/秒形式并转换为秒；不是支持全部 ISO 8601 时长的通用解析器。 */
function durationSeconds(value: unknown): number {
  const match = typeof value === 'string' && value.match(/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?$/)
  if (!match || (!match[1] && !match[2] && !match[3])) throw new Error('配置超时值格式异常')
  const seconds = Number(match[1] || 0) * 3600 + Number(match[2] || 0) * 60 + Number(match[3] || 0)
  if (!Number.isFinite(seconds) || seconds <= 0) throw new Error('配置超时值格式异常')
  return seconds
}
/** 根据配置定义读取 limits/flags 或时长，校验版本及字段类型，统一为页面 values。 */
function decode(definition: SettingDefinition, raw: unknown): EffectiveSetting {
  const row = object(raw)
  if (!Number.isInteger(row.version) || Number(row.version) < 0 || typeof row.source !== 'string') throw new Error('配置版本格式异常')
  const source: Record<string, unknown> = definition.container === 'duration'
    ? { requestTimeoutSeconds: durationSeconds(row.requestTimeout) }
    : object(row[definition.container])
  const values: Record<string, SettingValue> = {}
  for (const field of definition.fields) {
    const value = source[field.key]
    if (field.boolean ? typeof value !== 'boolean' : typeof value !== 'number' || !Number.isFinite(value)) throw new Error('配置字段格式异常')
    values[field.key] = value as SettingValue
  }
  return { version: Number(row.version), source: row.source, effectiveAt: typeof row.effectiveAt === 'string' ? row.effectiveAt : null, values }
}
/** 校验开关、数值范围、整数/六位小数及游客/用户限流关系；通过时返回 null，不代替服务端校验。 */
export function validateSetting(definition: SettingDefinition, values: Record<string, SettingValue>): string | null {
  for (const field of definition.fields) {
    const value = values[field.key]
    if (field.boolean) {
      if (typeof value !== 'boolean') return field.label + '必须为开关值'
    } else {
      if (typeof value !== 'number' || !Number.isFinite(value) || value < field.min! || value > field.max!) return field.label + '需在 ' + field.min + ' 到 ' + field.max + ' 之间'
      if (field.decimal ? Math.abs(value * 1000000 - Math.round(value * 1000000)) > 0.0000001 : !Number.isInteger(value)) return field.label + (field.decimal ? '最多保留六位小数' : '必须为整数')
    }
  }
  if (definition.key === 'rates' && Number(values.userRequestsPerHour) <= Number(values.guestRequestsPerHour)) return '登录用户上限须高于游客上限'
  return null
}
export const adminPlatformSettingsApi = {
  /** 读取当前生效值与历史，逐项解码；格式异常直接抛出，不用默认值掩盖。 */
  async read(definition: SettingDefinition): Promise<SettingSnapshot> {
    const raw = await apiClient.get<unknown>(definition.endpoint)
    const row = object(unwrapEnvelope<unknown>(raw))
    if (!Array.isArray(row.history)) throw new Error('配置历史格式异常')
    const history = row.history.map((entry: unknown) => {
      const item = object(entry)
      if (item.status !== 'ACTIVE' && item.status !== 'RETIRED') throw new Error('配置历史状态异常')
      return { ...decode(definition, { ...item, source: 'DATABASE_HISTORY' }), status: item.status }
    })
    return { effective: decode(definition, row.effective), history }
  },
  /** 提交定义允许的字段、确认标记和读取到的期望版本；冲突/超时不在此自动重发。 */
  async publish(definition: SettingDefinition, version: number, values: Record<string, SettingValue>): Promise<EffectiveSetting> {
    const error = validateSetting(definition, values)
    if (error || !Number.isInteger(version) || version < 0) throw new Error(error || '请先读取有效配置版本')
    const payload: Record<string, SettingValue> = { confirmed: true, expectedVersion: version }
    for (const field of definition.fields) payload[field.key] = values[field.key]!
    const raw = await apiClient.post<unknown>(definition.endpoint, payload)
    return decode(definition, unwrapEnvelope<unknown>(raw))
  },
}
