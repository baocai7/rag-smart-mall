import { describe, expect, it } from 'vitest'
import {
  calculateProfileCompleteness,
  greetingByHour,
  isValidPhone,
  isValidUsername,
  maskPhone,
  normalizeLoginAccount,
  normalizeUsername,
  passwordStrength,
} from '@/utils/account'
import { formatRmb } from '@/utils/money'

describe('account normalizer', () => {
  it('normalizes username and phone login accounts', () => {
    expect(normalizeUsername(' Alice ')).toBe('alice')
    expect(normalizeLoginAccount('13800000001')).toBe('13800000001')
    expect(normalizeLoginAccount('Alice')).toBe('alice')
    expect(isValidUsername('ab')).toBe(false)
    expect(isValidUsername('alice_01')).toBe(true)
    expect(isValidPhone('13800000001')).toBe(true)
    expect(isValidPhone('1380000000')).toBe(false)
    expect(maskPhone('13800000001')).toBe('138****0001')
  })

  it('scores password complexity without sending it anywhere', () => {
    expect(passwordStrength('short').level).toBe(0)
    expect(passwordStrength('abcdefgh').level).toBeGreaterThan(0)
    expect(passwordStrength('Abcdef12!').level).toBe(3)
  })

  it('greets by local hour', () => {
    expect(greetingByHour(new Date('2026-09-20T09:00:00'))).toBe('上午好')
    expect(greetingByHour(new Date('2026-09-20T15:00:00'))).toBe('下午好')
  })

  it('calculates profile completeness aligning with C04 prototype 85% baseline', () => {
    expect(calculateProfileCompleteness(null)).toBe(0)
    expect(calculateProfileCompleteness(undefined)).toBe(0)

    // 新注册仅有账号
    expect(calculateProfileCompleteness({ account: 'user123' })).toBe(25)

    // 账号 + 昵称
    expect(calculateProfileCompleteness({ account: 'user123', displayName: '小李' })).toBe(50)

    // 账号 + 昵称 + 手机号
    expect(
      calculateProfileCompleteness({
        account: '13800000001',
        displayName: '李同学',
        mobileMasked: '138****0001',
      }),
    ).toBe(70)

    // 原型 baseline：账号 + 昵称 + 手机号 + 已配置地址 = 85%
    expect(
      calculateProfileCompleteness(
        {
          account: '13800000001',
          displayName: '李同学',
          mobileMasked: '138****0001',
        },
        { hasAddress: true },
      ),
    ).toBe(85)

    // 完备资料：再补充头像或邮箱 = 100%
    expect(
      calculateProfileCompleteness(
        {
          account: '13800000001',
          displayName: '李同学',
          mobileMasked: '138****0001',
        },
        { hasAddress: true, hasAvatar: true },
      ),
    ).toBe(100)
  })
})

describe('formatRmb', () => {
  it('formats storefront prices without recomputing checkout totals', () => {
    expect(formatRmb('1099.00')).toBe('RMB 1,099')
  })
})
