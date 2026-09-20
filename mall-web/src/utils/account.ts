const USERNAME_PATTERN = /^[A-Za-z0-9_]{3,20}$/
const PHONE_PATTERN = /^1\d{10}$/

export function normalizeUsername(value: string) {
  return value.trim().toLowerCase()
}

export function normalizePhone(value: string) {
  return value.replace(/\s+/g, '').trim()
}

export function normalizeLoginAccount(value: string) {
  const phone = normalizePhone(value)
  if (PHONE_PATTERN.test(phone)) return phone
  return normalizeUsername(value)
}

export function isValidUsername(value: string) {
  return USERNAME_PATTERN.test(value.trim())
}

export function isValidPhone(value: string) {
  return PHONE_PATTERN.test(normalizePhone(value))
}

export function maskPhone(phone: string) {
  const normalized = normalizePhone(phone)
  if (normalized.length < 7) return normalized
  return `${normalized.slice(0, 3)}****${normalized.slice(-4)}`
}

export function passwordStrength(password: string) {
  if (!password) return { label: '未输入', level: 0 }
  let score = 0
  if (password.length >= 8) score += 1
  if (/[A-Za-z]/.test(password) && /\d/.test(password)) score += 1
  if (/[^A-Za-z0-9]/.test(password) || password.length >= 12) score += 1
  const labels = ['弱', '中', '较强', '强'] as const
  return { label: labels[score], level: score }
}

export function greetingByHour(date = new Date()) {
  const hour = date.getHours()
  if (hour < 5) return '夜深了'
  if (hour < 11) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
}

export { USERNAME_PATTERN, PHONE_PATTERN }
