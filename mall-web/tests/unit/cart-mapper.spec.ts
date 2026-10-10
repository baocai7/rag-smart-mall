import { describe, expect, it } from 'vitest'
import { mapCartItemDto, normalizeCartPayload } from '@/api/domains/cart/cart.mapper'
import type { CartLine } from '@/types/commerce'

describe('cart mapper', () => {
  it('maps backend cart items to storefront CartLine', () => {
    const line = mapCartItemDto({
      productId: '88010001',
      skuId: '88020001',
      title: 'Wireless Headphones',
      skuCode: 'DEMO-HEADPHONE-BLACK',
      specs: { Color: 'Black' },
      cover: '/api/v1/files/88030001/content',
      quantity: 2,
      selected: true,
      currentPrice: '89.90',
      availableQuantity: 120,
      lineAmount: '179.80',
      valid: true,
      validity: 'VALID',
    })

    expect(line).toMatchObject({
      id: '88020001',
      skuId: '88020001',
      unitPrice: '89.90',
      specsText: 'Color:Black',
      issue: null,
      stockHint: 120,
    })
  })

  it('maps invalidity codes to CartLineIssue', () => {
    expect(mapCartItemDto({
      productId: '1',
      skuId: '2',
      title: 'x',
      skuCode: 'x',
      specs: {},
      cover: '',
      quantity: 1,
      selected: false,
      currentPrice: '1.00',
      availableQuantity: 0,
      lineAmount: '1.00',
      valid: false,
      validity: 'PRODUCT_OFF_SALE',
    }).issue).toBe('OFF_SALE')

    expect(mapCartItemDto({
      productId: '1',
      skuId: '2',
      title: 'x',
      skuCode: 'x',
      specs: {},
      cover: '',
      quantity: 1,
      selected: false,
      currentPrice: '1.00',
      availableQuantity: 0,
      lineAmount: '1.00',
      valid: false,
      validity: 'INSUFFICIENT_STOCK',
    }).issue).toBe('OUT_OF_STOCK')
  })

  it('accepts mock CartLine arrays unchanged', () => {
    const mock: CartLine[] = [
      {
        id: 'sku-1',
        productId: 'p1',
        skuId: 'sku-1',
        title: 'Demo',
        brand: 'Acme',
        cover: '',
        specsText: 'Color:Red',
        unitPrice: '10.00',
        quantity: 1,
        selected: true,
        issue: null,
      },
    ]
    expect(normalizeCartPayload(mock)).toEqual(mock)
  })

  it('normalizes backend snapshot payloads', () => {
    const lines = normalizeCartPayload({
      items: [
        {
          productId: '1',
          skuId: '9',
          title: 'Item',
          skuCode: 'C',
          specs: { Size: 'M' },
          cover: '/c',
          quantity: 1,
          selected: true,
          currentPrice: '3.00',
          availableQuantity: 4,
          lineAmount: '3.00',
          valid: true,
          validity: 'VALID',
        },
      ],
      summary: {
        lineCount: 1,
        totalQuantity: 1,
        selectedQuantity: 1,
        selectedAmount: '3.00',
        hasInvalidSelectedItems: false,
      },
    })
    expect(lines).toHaveLength(1)
    expect(lines[0]?.skuId).toBe('9')
    expect(lines[0]?.specsText).toBe('Size:M')
  })
})
