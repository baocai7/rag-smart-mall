/**
 * 日期时间与幂等键工具模块：
 * 统一以 Asia/Shanghai 时区格式化时间文本、判断同日以及生成带前缀的幂等键。
 */

/** 统一展示使用的上海时区标识 */
const SHANGHAI = 'Asia/Shanghai'

/**
 * 将 ISO 时间字符串拆解为上海时区下的年/月/日/时/分各字段。
 * @param value 时间字符串
 * @returns 各时间字段对象，解析失败时返回 `null`
 */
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
  /** 从 Intl 分片结果中提取指定类型的数值片段 */
  const get = (type: Intl.DateTimeFormatPartTypes) => parts.find((part) => part.type === type)?.value || ''
  return {
    year: get('year'),
    month: get('month'),
    day: get('day'),
    hour: get('hour'),
    minute: get('minute'),
  }
}

/**
 * 将时间字符串格式化为 `YYYY-MM-DD HH:mm`（上海时区）。
 * @param value ISO 时间字符串
 * @returns 格式化后的日期时间字符串；空值返回空串，无效格式原样返回
 */
export function formatDateTime(value?: string) {
  if (!value) return ''
  const parts = dateParts(value)
  if (!parts) return value
  return `${parts.year}-${parts.month}-${parts.day} ${parts.hour}:${parts.minute}`
}

/**
 * 将时间字符串格式化为省略年份的短格式 `MM-DD HH:mm`。
 * @param value ISO 时间字符串
 * @returns 短格式日期时间字符串
 */
export function formatShortDateTime(value?: string) {
  const full = formatDateTime(value)
  return full.length > 5 ? full.slice(5) : full
}

/**
 * 生成面向会话列表的相对/友好时间戳（3 分钟内显示「刚刚」，当天显示 `HH:mm`，跨天显示 `MM-DD HH:mm`）。
 * @param value ISO 时间字符串
 * @returns 友好时间戳文案
 */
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

/**
 * 判断两个时间在上海时区下是否属于同一天。
 * @param value 待判断的时间字符串
 * @param other 对比基准时间，默认为当前时间
 * @returns 是否为上海时区的同一自然日
 */
export function isSameShanghaiDay(value?: string, other = new Date().toISOString()) {
  if (!value) return false
  const left = dateParts(value)
  const right = dateParts(other)
  return Boolean(left && right && left.year === right.year && left.month === right.month && left.day === right.day)
}

/**
 * 生成带指定前缀的请求幂等键（基于 `crypto.randomUUID`）。
 * @param prefix 幂等键前缀，默认 `'idem'`
 * @returns 格式为 `<prefix>-<uuid>` 的幂等键
 */
export function createIdempotencyKey(prefix = 'idem') {
  return `${prefix}-${crypto.randomUUID()}`
}
