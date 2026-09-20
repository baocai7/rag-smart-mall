const SENSITIVE = /token|password|authorization|cookie|csrf|secret/i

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

export function reportError(error: unknown, context?: Record<string, unknown>) {
  if (!import.meta.env.DEV) return
  console.warn('[mall-web]', redactUnknown(error), context ? redactUnknown(context) : '')
}
