import { describe, expect, it } from 'vitest'
import { AFTER_SALE_TYPES } from '@/types/commerce'

describe('售后类型契约', () => {
  it('只开放与当前数据库约束一致的两种类型', () => {
    expect(AFTER_SALE_TYPES).toEqual(['RETURN_REFUND', 'REFUND_ONLY'])
    expect(AFTER_SALE_TYPES).not.toContain('EXCHANGE')
  })
})
