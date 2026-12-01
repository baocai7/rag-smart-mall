const SENSITIVE = /token|password|authorization|cookie|csrf|secret/i

/** 按敏感词递归遮盖字符串或对象键；没有循环引用检测，也不是对任意日志内容的完整脱敏保证。 */
export function redactUnknown(value: unknown): unknown {
  if (typeof value === 'string') {
    return SENSITIVE.test(value) ? '[redacted]' : value
  }
  if (Array.isArray(value)) return value.map(redactUnknown)
  if (value && typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>).map(([key, item]) => [
      key,
      SENSITIVE.test(key) ? '[redacted]' : redactUnknown(item),
    ])
    return Object.fromEntries(entries)
  }
  return value
}

/** 当前仅在开发环境写控制台；未接入远程错误上报，生产环境直接返回。 */
export function reportError(error: unknown, context?: Record<string, unknown>) {
  if (!import.meta.env.DEV) return
  console.warn('[mall-web]', redactUnknown(error), context ? redactUnknown(context) : '')
}
