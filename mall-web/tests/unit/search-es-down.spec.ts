import { describe, expect, it } from 'vitest'
import { isSearchEsDownQuery, stripSearchEsDownFlag } from '@/mocks/catalog-db'

describe('search ES-down flag', () => {
  it('detects and strips the dev simulation marker', () => {
    expect(isSearchEsDownQuery({ q: '耳机 __es_down__' })).toBe(true)
    expect(isSearchEsDownQuery({ q: '耳机' })).toBe(false)
    expect(stripSearchEsDownFlag({ q: '耳机 __es_down__', page: 2 })).toEqual({
      q: '耳机',
      page: 2,
    })
  })
})
