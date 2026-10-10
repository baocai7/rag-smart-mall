import { describe, expect, it } from 'vitest'
import {
  buildProductStockFact,
  isProductStockQuestion,
} from '@/api/domains/catalog/product-stock-fact'
import type { ProductDetail } from '@/types/catalog'

function stubDetail(overrides: Partial<ProductDetail> = {}): ProductDetail {
  return {
    id: '88010001',
    title: '智听 Pro 降噪耳机',
    brand: '智听',
    price: '899.00',
    cover: '/c',
    onSale: true,
    categoryId: '1',
    categoryName: '耳机',
    images: [],
    sellingPoints: [],
    description: '',
    usageSummary: '',
    specsTable: [],
    defaultSkuId: 'sku-1',
    skus: [
      {
        id: 'sku-1',
        code: 'ZT-PRO-BK',
        specs: { 颜色: '黑色' },
        price: '899.00',
        stockHint: 26,
        onSale: true,
      },
    ],
    specAxes: [],
    ...overrides,
  }
}

describe('isProductStockQuestion', () => {
  it('detects stock intent', () => {
    expect(isProductStockQuestion('现在有库存吗？')).toBe(true)
    expect(isProductStockQuestion('还有货吗')).toBe(true)
    expect(isProductStockQuestion('保修多久')).toBe(false)
  })
})

describe('buildProductStockFact', () => {
  it('labels source as product detail API and uses stockHint copy', () => {
    const fact = buildProductStockFact(stubDetail())
    expect(fact.toolResult.source).toContain('商品详情 API')
    expect(fact.toolResult.toolName).toBe('get_product_stock_hint')
    expect(fact.text).toContain('stockHint')
    expect(fact.text).toContain('不是 MCP')
    expect(fact.text).toContain('库存提示约 26 件')
  })

  it('handles off-sale without inventing stock', () => {
    const fact = buildProductStockFact(stubDetail({ onSale: false, skus: [] }))
    expect(fact.text).toContain('不可售')
    expect(fact.toolResult.fields.some((f) => f.label === '库存提示')).toBe(false)
  })
})
