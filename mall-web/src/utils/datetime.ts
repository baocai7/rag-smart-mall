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

export function formatSessionStamp(value?: string) {
  if (!value) return ''
  const parts = dateParts(value)
  if (!parts) return value
  const now = dateParts(new Date().toISOString())
  if (now && parts.year === now.year && parts.month === now.month && parts.day === now.day) {
    const then = new Date(value).getTime()
    if (!Number.isNaN(then) && Date.now() - then < 3 * 60 * 1000) return '刚刚'
    return `${parts.hour}:${parts.minute}`
  }
  return formatShortDateTime(value)
}

export function isSameShanghaiDay(value?: string, other = new Date().toISOString()) {
  if (!value) return false
  const left = dateParts(value)
  const right = dateParts(other)
  return Boolean(left && right && left.year === right.year && left.month === right.month && left.day === right.day)
}

export function createIdempotencyKey(prefix = 'idem') {
  return `${prefix}-${crypto.randomUUID()}`
}
