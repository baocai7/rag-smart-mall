import { describe, expect, it } from 'vitest'
import { ADMIN_INVENTORY_ENDPOINTS } from '@/api/endpoints'

describe('ADMIN_INVENTORY_ENDPOINTS', () => {
  it('warehouses is fixed path', () => {
    expect(ADMIN_INVENTORY_ENDPOINTS.warehouses).toBe('/admin/warehouses')
  })

  it('list omits empty query', () => {
    expect(ADMIN_INVENTORY_ENDPOINTS.list()).toBe('/admin/inventory')
    expect(ADMIN_INVENTORY_ENDPOINTS.list({})).toBe('/admin/inventory')
  })

  it('list encodes filters and pagination', () => {
    expect(
      ADMIN_INVENTORY_ENDPOINTS.list({
        warehouseId: '10',
        skuId: '20',
        q: '香薰',
        page: 2,
        size: 20,
      }),
    ).toBe('/admin/inventory?warehouseId=10&skuId=20&q=%E9%A6%99%E8%96%B0&page=2&size=20')
  })

  it('logs and adjust encode inventory id', () => {
    expect(ADMIN_INVENTORY_ENDPOINTS.logs('9', 1, 20)).toBe('/admin/inventory/9/logs?page=1&size=20')
    expect(ADMIN_INVENTORY_ENDPOINTS.adjust('9')).toBe('/admin/inventory/9/adjustments')
    expect(ADMIN_INVENTORY_ENDPOINTS.logs('a/b', 3, 10)).toBe(
      '/admin/inventory/a%2Fb/logs?page=3&size=10',
    )
  })
})
