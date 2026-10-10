import { describe, expect, it } from 'vitest'
import { composeHomeRecommendations } from '@/api/domains/recommend/recommend.mapper'
import type { ProductSummary } from '@/types/catalog'

function product(id: string, overrides: Partial<ProductSummary> = {}): ProductSummary {
  return {
    id,
    title: `P${id}`,
    brand: 'Acme',
    price: '99.00',
    cover: '/c',
    onSale: true,
    categoryId: '1',
    categoryName: '耳机',
    ...overrides,
  }
}

describe('recommend mapper', () => {
  it('assigns POPULAR/NEW/SCENE channels without SESSION or CF', () => {
    const items = composeHomeRecommendations([
      product('1'),
      product('2', { subtitle: '新品亮点' }),
      product('3'),
      product('4', { onSale: false }),
    ])
    expect(items).toHaveLength(3)
    expect(items.map((item) => item.channel)).toEqual(['POPULAR', 'NEW', 'SCENE'])
    expect(items[1]?.reason).toBe('新品亮点')
  })
})
