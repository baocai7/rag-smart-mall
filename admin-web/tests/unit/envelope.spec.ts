import { describe, expect, it } from 'vitest'
import { unwrapEnvelope } from '@/api/envelope'

/**
 * `unwrapEnvelope` 的单测。
 *
 * 它是「后端响应格式的唯一适配点」：`apiClient` 的响应拦截器返回的是**信封本身**
 * （`{ code, message, data, traceId, timestamp }`），业务层靠本函数取 `data`。
 * 判定规则是「对象且含 `data` 键」，看起来简单，但这里写错的表现是
 * **整页拿不到数据**或**拿到信封当数据用**（然后在模板里读到 undefined 空白一片），
 * 所以把边界逐条钉住。
 */
describe('unwrapEnvelope', () => {
  it('标准信封 → 取出 data', () => {
    const payload = {
      code: '0',
      message: 'success',
      data: { id: '88010001', title: '无线耳机' },
      traceId: 'trace_1',
      timestamp: '2026-09-29T12:00:00Z',
    }
    expect(unwrapEnvelope(payload)).toEqual({ id: '88010001', title: '无线耳机' })
  })

  it('data 为 null → 返回 null（不是返回信封）', () => {
    expect(unwrapEnvelope({ code: '0', message: 'success', data: null })).toBeNull()
  })

  it('data 为 falsy 值也要正确取出（不能用真值判断）', () => {
    expect(unwrapEnvelope({ data: false })).toBe(false)
    expect(unwrapEnvelope({ data: 0 })).toBe(0)
    expect(unwrapEnvelope({ data: '' })).toBe('')
  })

  it('只解一层：data 里再有 data 键时，返回内层对象本身', () => {
    const payload = { data: { data: 1 } }
    expect(unwrapEnvelope(payload)).toEqual({ data: 1 })
  })

  it('对象但没有 data 键 → 原样返回（后端换成裸返回体时仍可用）', () => {
    const bare = { id: '1', name: '裸返回体' }
    expect(unwrapEnvelope(bare)).toBe(bare)
  })

  it('数组 → 原样返回（数组没有 data 键）', () => {
    const list = [{ id: '1' }, { id: '2' }]
    expect(unwrapEnvelope(list)).toBe(list)
  })

  it('原始值 / null / undefined → 原样返回', () => {
    expect(unwrapEnvelope(null)).toBeNull()
    expect(unwrapEnvelope(undefined)).toBeUndefined()
    expect(unwrapEnvelope('文本')).toBe('文本')
    expect(unwrapEnvelope(42)).toBe(42)
    expect(unwrapEnvelope(false)).toBe(false)
  })

  it('信封里的 code / message / traceId 不会泄漏到业务层', () => {
    const result = unwrapEnvelope<{ id: string }>({
      code: '0',
      message: 'success',
      data: { id: '1' },
      traceId: 'trace_x',
    })
    expect(result).toEqual({ id: '1' })
    expect(result).not.toHaveProperty('code')
    expect(result).not.toHaveProperty('traceId')
  })

  it('204 无响应体时拦截器返回空串，本函数原样透传（不再报错）', () => {
    expect(unwrapEnvelope('')).toBe('')
  })
})
