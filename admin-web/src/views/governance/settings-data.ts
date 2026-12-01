/**
 * 系统参数与限流降级领域辅助（对照 mall-ui-prototype/admin/settings.html B21）。
 */

export interface FeatureToggles {
  aiChat: boolean
  aiGuide: boolean
  recommendation: boolean
  guestAiChat: boolean
}

export interface SettingLimits {
  guestRateLimit: number
  userRateLimit: number
  maxCitations: number
  modelTimeoutSeconds: number
  orderRetentionMinutes: number
}

export interface ConfigTimelineItem {
  id: string
  timeText: string
  operator: string
  versionNo: number
  summary: string
}

// 旧参数界面的演示初值，与当前配置卡服务端读取值不是同一份权威快照。
export const INITIAL_FEATURE_TOGGLES: FeatureToggles = {
  aiChat: true,
  aiGuide: true,
  recommendation: true,
  guestAiChat: true,
}

export const INITIAL_SETTING_LIMITS: SettingLimits = {
  guestRateLimit: 20,
  userRateLimit: 100,
  maxCitations: 5,
  modelTimeoutSeconds: 15,
  orderRetentionMinutes: 30,
}

// 固定原型发布历史，不是真实配置审计记录。
export const INITIAL_TIMELINE_ITEMS: ConfigTimelineItem[] = [
  {
    id: 'tl-3',
    timeText: '09-01 10:00',
    operator: '管理员',
    versionNo: 23,
    summary: '发布 v23：游客限流 10 → 20 次/小时',
  },
  {
    id: 'tl-2',
    timeText: '08-28 15:20',
    operator: '管理员',
    versionNo: 22,
    summary: '发布 v22：开启 AI 导购模式',
  },
  {
    id: 'tl-1',
    timeText: '08-20 09:05',
    operator: '管理员',
    versionNo: 21,
    summary: '发布 v21：模型超时阈值 10s → 15s',
  },
]

// 此辅助只做数值与范围比较；提示虽含“整数”，实现没有检查整数性或有限数。
export function validateSettingLimits(limits: SettingLimits): { valid: boolean; error?: string } {
  if (isNaN(limits.guestRateLimit) || limits.guestRateLimit <= 0) {
    return { valid: false, error: '游客问答限流必须为大于 0 的整数' }
  }
  if (isNaN(limits.userRateLimit) || limits.userRateLimit <= limits.guestRateLimit) {
    return { valid: false, error: '登录用户问答限流必须高于游客限流' }
  }
  if (isNaN(limits.maxCitations) || limits.maxCitations < 1 || limits.maxCitations > 10) {
    return { valid: false, error: '单次回答最大引用数需在 1 到 10 之间' }
  }
  if (isNaN(limits.modelTimeoutSeconds) || limits.modelTimeoutSeconds < 3 || limits.modelTimeoutSeconds > 60) {
    return { valid: false, error: '模型超时阈值需在 3 到 60 秒之间' }
  }
  if (isNaN(limits.orderRetentionMinutes) || limits.orderRetentionMinutes < 5 || limits.orderRetentionMinutes > 120) {
    return { valid: false, error: '订单支付保留时长需在 5 到 120 分钟之间' }
  }
  return { valid: true }
}

// 只组合版本与发布状态文案，不读取或发布配置。
export function formatConfigVersionTag(versionNo: number, isPublished = true): string {
  return `配置版本 v${versionNo} · ${isPublished ? '已发布' : '草稿'}`
}
