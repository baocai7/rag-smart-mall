const SHANGHAI = 'Asia/Shanghai'

function dateParts(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  const parts = new Intl.DateTimeFormat('zh-CN', {
    timeZone: SHANGHAI,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(date)
  const get = (type: Intl.DateTimeFormatPartTypes) => parts.find((part) => part.type === type)?.value || ''
  return {
    year: get('year'),
    month: get('month'),
    day: get('day'),
    hour: get('hour'),
    minute: get('minute'),
  }
}

export function formatDateTime(value?: string) {
  if (!value) return ''
  const parts = dateParts(value)
  if (!parts) return value
  return `${parts.year}-${parts.month}-${parts.day} ${parts.hour}:${parts.minute}`
}

export function formatShortDateTime(value?: string) {
  const full = formatDateTime(value)
  return full.length > 5 ? full.slice(5) : full
}

export function createIdempotencyKey(prefix = 'idem') {
  return `${prefix}-${crypto.randomUUID()}`
}
