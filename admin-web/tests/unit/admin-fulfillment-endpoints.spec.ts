import { describe, expect, it } from 'vitest'
import { ADMIN_FULFILLMENT_ENDPOINTS } from '@/api/endpoints'

describe('ADMIN_FULFILLMENT_ENDPOINTS', () => {
  it('listOrders omits empty query', () => {
    expect(ADMIN_FULFILLMENT_ENDPOINTS.listOrders()).toBe('/admin/fulfillment/orders')
    expect(ADMIN_FULFILLMENT_ENDPOINTS.listOrders({})).toBe('/admin/fulfillment/orders')
  })

  it('listOrders encodes status and pagination', () => {
    expect(
      ADMIN_FULFILLMENT_ENDPOINTS.listOrders({
        status: 'PAID',
        warehouseId: '10',
        page: 2,
        size: 20,
      }),
    ).toBe('/admin/fulfillment/orders?warehouseId=10&status=PAID&page=2&size=20')
  })

  it('claim / ship / events encode path ids', () => {
    expect(ADMIN_FULFILLMENT_ENDPOINTS.claim('1', '2')).toBe(
      '/admin/fulfillment/orders/1/warehouses/2/claim',
    )
    expect(ADMIN_FULFILLMENT_ENDPOINTS.ship('9')).toBe('/admin/fulfillment/shipments/9/ship')
    expect(ADMIN_FULFILLMENT_ENDPOINTS.appendEvent('9')).toBe(
      '/admin/fulfillment/shipments/9/events',
    )
    expect(ADMIN_FULFILLMENT_ENDPOINTS.appendMockEvent('9')).toBe(
      '/admin/fulfillment/shipments/9/mock-events',
    )
    expect(ADMIN_FULFILLMENT_ENDPOINTS.claim('a/b', 'c d')).toBe(
      '/admin/fulfillment/orders/a%2Fb/warehouses/c%20d/claim',
    )
  })
})
