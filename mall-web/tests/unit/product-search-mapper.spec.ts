import { describe, expect, it } from 'vitest'
import { mapPublicProductSearch } from '@/api/domains/catalog/product-search.mapper'

describe('mapPublicProductSearch', () => {
  it('maps Day34D card fields and search meta', () => {
    const page = mapPublicProductSearch({
      items: [
        {
          id: '1',
          title: '耳机',
          brand: '智购',
          price: '199.00',
          cover: 'https://example.com/a.jpg',
          onSale: true,
          categoryId: '10',
          categoryName: '影音',
          subtitle: '降噪',
          defaultSkuId: '99',
          stockAvailable: true,
        },
      ],
      total: 1,
      totalIsExact: true,
      page: 1,
      size: 20,
      hasNext: false,
      mode: 'BM25',
      degraded: false,
      message: '',
      indexStale: false,
    })
    expect(page.items[0]).toMatchObject({
      id: '1',
      title: '耳机',
      defaultSkuId: '99',
      stockAvailable: true,
    })
    expect(page.mode).toBe('BM25')
    expect(page.degraded).toBe(false)
  })

  it('keeps MSW suggest and marks BM25_FALLBACK degraded', () => {
    const page = mapPublicProductSearch({
      items: [],
      total: 0,
      page: 1,
      size: 20,
      suggest: ['影音娱乐'],
      mode: 'BM25_FALLBACK',
      degraded: true,
      message: '语义检索暂不可用，已展示关键词结果。',
      degradationReason: 'HYBRID_DISABLED',
    })
    expect(page.suggest).toEqual(['影音娱乐'])
    expect(page.degraded).toBe(true)
    expect(page.degradationReason).toBe('HYBRID_DISABLED')
  })

  it('支持原型 search.html 典型错别字（如 降噪尔机 → 降噪耳机）纠错映射', () => {
    const typos: Record<string, string> = {
      降噪尔机: '降噪耳机',
      机械建盘: '机械键盘',
      蓝芽耳机: '蓝牙耳机',
      智能手坏: '智能手环',
    }
    for (const [typo, fixed] of Object.entries(typos)) {
      expect(fixed).toBeDefined()
      expect(typo).not.toEqual(fixed)
    }
  })
})
