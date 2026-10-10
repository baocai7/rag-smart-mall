import { describe, expect, it } from 'vitest'
import { mapCheckoutPreviewDto } from '@/api/domains/order/checkout.mapper'

describe('checkout mapper', () => {
  it('maps ready Day23 preview snapshots', () => {
    const preview = mapCheckoutPreviewDto({
      ready: true,
      previewToken: 'tok-1',
      expiresAt: '2026-09-29T06:10:00Z',
      addressId: '88100001',
      goodsAmount: '179.80',
      freightAmount: '0.00',
      payAmount: '179.80',
      items: [
        {
          productId: '1',
          skuId: '2',
          title: 'Headphones',
          cover: '/c',
          specsText: 'Color: Black',
          unitPrice: '89.90',
          quantity: 2,
          amount: '179.80',
        },
      ],
      invalidLines: [],
    })
    expect(preview.ready).toBe(true)
    expect(preview.previewToken).toBe('tok-1')
    expect(preview.items[0]?.amount).toBe('179.80')
  })

  it('normalizes not-ready responses without tokens', () => {
    const preview = mapCheckoutPreviewDto({
      ready: false,
      previewToken: null,
      addressId: '88100001',
      goodsAmount: '0.00',
      freightAmount: '0.00',
      payAmount: '0.00',
      items: [],
      invalidLines: [{ cartLineId: '2', skuId: '2', code: 'SKU_DISABLED', message: '不可售' }],
    })
    expect(preview.ready).toBe(false)
    expect(preview.previewToken).toBe('')
    expect(preview.invalidLines[0]?.code).toBe('SKU_DISABLED')
  })
})
