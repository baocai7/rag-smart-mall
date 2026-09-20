import { describe, expect, it } from 'vitest'
import {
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
})

describe('formatRmb', () => {
  it('formats storefront prices without recomputing checkout totals', () => {
    expect(formatRmb('1099.00')).toBe('RMB 1,099')
  })
})
