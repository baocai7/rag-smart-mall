import { describe, expect, it } from 'vitest'
import { guestMergeNoteCopy } from '@/utils/cart'

describe('guestMergeNoteCopy', () => {
  it('uses merged titles and does not invent names', () => {
    expect(guestMergeNoteCopy([])).toBe('')
    expect(guestMergeNoteCopy(['智能香薰灯'])).toBe(
      '登录前的临时购物车已合并，新增 1 件「智能香薰灯」。',
    )
    expect(guestMergeNoteCopy(['耳机', '键盘'])).toBe('登录前的临时购物车已合并，新增 2 件商品。')
  })
})
