/**
 * 敏感信息脱敏工具函数 —— 依据项目合规与安全要求（Day 62 用例）。
 * 提供手机号、邮箱、密钥与姓名的展示掩码；仅对调用处传入值生效，不自动扫描界面或日志。
 * 不匹配格式的手机号/邮箱可能原样返回，不能把这些函数当作任意文本的秘密检测器。
 */

/** 手机号脱敏：保留前 3 后 4，中间打码 */
export function maskPhone(phone?: string | null): string {
  if (!phone) return ''
  const cleaned = phone.trim()
  if (cleaned.length < 7) return cleaned
  return cleaned.replace(/^(\d{3})\d+(\d{4})$/, '$1****$2')
}

/** 邮箱脱敏：保留用户名首尾字符与域名，中间打码 */
export function maskEmail(email?: string | null): string {
  if (!email) return ''
  const trimmed = email.trim()
  const atIndex = trimmed.indexOf('@')
  if (atIndex <= 0) return trimmed
  const user = trimmed.slice(0, atIndex)
  const domain = trimmed.slice(atIndex + 1)
  if (user.length <= 2) {
    return `${user[0] ?? ''}***@${domain}`
  }
  return `${user[0]}***${user[user.length - 1]}@${domain}`
}

/** 密钥/Token 掩码：仅保留前缀和末尾 4 位 */
export function maskApiKey(key?: string | null): string {
  if (!key) return ''
  const trimmed = key.trim()
  if (trimmed.length <= 8) return '****'
  return `${trimmed.slice(0, 3)}****${trimmed.slice(-4)}`
}

/** 真实姓名脱敏：双字隐藏后一位，三字及以上隐藏中间字符 */
export function maskName(name?: string | null): string {
  if (!name) return ''
  const trimmed = name.trim()
  if (trimmed.length <= 1) return trimmed
  if (trimmed.length === 2) return `${trimmed[0]}*`
  return `${trimmed[0]}${'*'.repeat(trimmed.length - 2)}${trimmed[trimmed.length - 1]}`
}
