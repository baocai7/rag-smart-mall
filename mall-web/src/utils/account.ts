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

export type ProfileCompletenessOptions = {
  hasAddress?: boolean
  hasAvatar?: boolean
  hasEmail?: boolean
}

/**
 * 个人资料完整度计算（对齐 mall-ui-prototype/account.html 基线 85%）
 * 1. 账号存在 (25%)
 * 2. 昵称/显示名已设置 (25%)
 * 3. 手机号已绑定或账号即手机号 (20%)
 * 4. 收货地址已配置 (15%)
 * 5. 补充资料（头像或邮箱）(15%)
 */
export function calculateProfileCompleteness(
  user?: Partial<{ account?: string; username?: string; displayName?: string; nickname?: string; mobileMasked?: string }> | null,
  options: ProfileCompletenessOptions = {},
): number {
  if (!user) return 0
  let score = 0
  if (user.account || user.username) {
    score += 25
  }
  const name = user.displayName || user.nickname
  if (name && name.trim().length > 0 && name !== '同学') {
    score += 25
  }
  if (user.mobileMasked || (user.account && PHONE_PATTERN.test(user.account))) {
    score += 20
  }
  if (options.hasAddress) {
    score += 15
  }
  if (options.hasAvatar || options.hasEmail) {
    score += 15
  }
  return Math.min(100, Math.max(0, score))
}

export { USERNAME_PATTERN, PHONE_PATTERN }
