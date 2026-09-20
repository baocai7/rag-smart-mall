import { describe, expect, it } from 'vitest'
import { isSafeReturnUrl } from '@/utils/safe-url'

describe('isSafeReturnUrl', () => {
  it('accepts in-app paths only', () => {
    expect(isSafeReturnUrl('/cart')).toBe(true)
    expect(isSafeReturnUrl('https://evil.example')).toBe(false)
    expect(isSafeReturnUrl('//evil.example')).toBe(false)
    expect(isSafeReturnUrl('/admin/users', '/admin')).toBe(true)
    expect(isSafeReturnUrl('/cart', '/admin')).toBe(false)
  })
})
