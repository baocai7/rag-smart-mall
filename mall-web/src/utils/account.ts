/**
 * 账号与个人资料工具模块：提供用户名/手机号归一化、校验、脱敏、密码强度评估及资料完整度计算。
 */

/** 用户名合法格式正则（3~20 位字母、数字或下划线） */
const USERNAME_PATTERN = /^[A-Za-z0-9_]{3,20}$/
/** 中国大陆手机号格式正则（1 开头 11 位数字） */
const PHONE_PATTERN = /^1\d{10}$/

/**
 * 归一化用户名：去除首尾空白并转为小写。
 * @param value 原始用户名字符串
 * @returns 归一化后的用户名
 */
export function normalizeUsername(value: string) {
  return value.trim().toLowerCase()
}

/**
 * 归一化手机号：移除所有空白字符并去除首尾空格。
 * @param value 原始手机号字符串
 * @returns 清理后的手机号字符串
 */
export function normalizePhone(value: string) {
  return value.replace(/\s+/g, '').trim()
}

/**
 * 归一化登录账号输入：若符合手机号格式则按手机号返回，否则按用户名归一化处理。
 * @param value 用户输入的登录账号（手机号或用户名）
 * @returns 归一化后的登录账号
 */
export function normalizeLoginAccount(value: string) {
  const phone = normalizePhone(value)
  if (PHONE_PATTERN.test(phone)) return phone
  return normalizeUsername(value)
}

/**
 * 校验用户名是否符合规范（3~20 位字母、数字或下划线）。
 * @param value 待校验的用户名
 * @returns 是否为合法用户名
 */
export function isValidUsername(value: string) {
  return USERNAME_PATTERN.test(value.trim())
}

/**
 * 校验手机号是否为合法的 11 位中国大陆号码。
 * @param value 待校验的手机号
 * @returns 是否为合法手机号
 */
export function isValidPhone(value: string) {
  return PHONE_PATTERN.test(normalizePhone(value))
}

/**
 * 对手机号进行中间四位脱敏展示（如 `138****8000`）；不足 7 位时原样返回。
 * @param phone 原始手机号
 * @returns 脱敏后的手机号字符串
 */
export function maskPhone(phone: string) {
  const normalized = normalizePhone(phone)
  if (normalized.length < 7) return normalized
  return `${normalized.slice(0, 3)}****${normalized.slice(-4)}`
}

/**
 * 评估密码复杂度等级与提示标签（基于长度、字母数字组合及特殊字符）。
 * @param password 待评估的密码
 * @returns 包含强度文案 `label` 和等级 `level`（0~3）的对象
 */
export function passwordStrength(password: string) {
  if (!password) return { label: '未输入', level: 0 }
  let score = 0
  if (password.length >= 8) score += 1
  if (/[A-Za-z]/.test(password) && /\d/.test(password)) score += 1
  if (/[^A-Za-z0-9]/.test(password) || password.length >= 12) score += 1
  const labels = ['弱', '中', '较强', '强'] as const
  return { label: labels[score], level: score }
}

/**
 * 根据当前小时数生成时段问候语。
 * @param date 参考时间对象，默认为当前时间
 * @returns 时段问候语（夜深了/上午好/中午好/下午好/晚上好）
 */
export function greetingByHour(date = new Date()) {
  const hour = date.getHours()
  if (hour < 5) return '夜深了'
  if (hour < 11) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
}

/** 个人资料完整度计算的可选补充项标记 */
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
 *
 * @param user 用户基础信息对象
 * @param options 收货地址、头像、邮箱等补充资料标记
 * @returns 0~100 的资料完整度百分比整数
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
