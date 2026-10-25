import { beforeEach, describe, expect, it, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useCartBadgeStore } from '@/stores/cartBadge'
import { useCartStore } from '@/stores/cart'
import { cartApi } from '@/api/commerce'
import type { CartLine } from '@/types/commerce'

describe('Shopping Guide Add-to-Cart & Cart Badge Animation Contract', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.restoreAllMocks()
    vi.useFakeTimers()
  })

  it('useCartBadgeStore triggerBump triggers bumped state and resets after timeout', () => {
    const badge = useCartBadgeStore()
    expect(badge.bumped).toBe(false)
    expect(badge.count).toBe(0)

    badge.triggerBump()
    expect(badge.bumped).toBe(true)

    // Advance timers by 450ms
    vi.advanceTimersByTime(450)
    expect(badge.bumped).toBe(false)
  })

  it('useCartBadgeStore bump increments count and triggers bump animation', () => {
    const badge = useCartBadgeStore()
    badge.setCount(2)
    expect(badge.count).toBe(2)

    badge.bump(1)
    expect(badge.count).toBe(3)
    expect(badge.bumped).toBe(true)

    vi.advanceTimersByTime(450)
    expect(badge.bumped).toBe(false)
  })

  it('cart.add updates lines and triggers badge bump animation', async () => {
    const badge = useCartBadgeStore()
    const cart = useCartStore()

    const mockLines: CartLine[] = [
      {
        id: 'line-1',
        skuId: 'sku-1',
        productId: 'prod-1',
        title: '智听 Pro 降噪耳机',
        unitPrice: '899.00',
        quantity: 1,
        selected: true,
      },
    ]

    vi.spyOn(cartApi, 'add').mockResolvedValue(mockLines)

    expect(badge.count).toBe(0)
    expect(badge.bumped).toBe(false)

    await cart.add('prod-1', 'sku-1', 1)

    expect(cartApi.add).toHaveBeenCalledWith(null, {
      productId: 'prod-1',
      skuId: 'sku-1',
      quantity: 1,
    })
    expect(badge.count).toBe(1)
    expect(badge.bumped).toBe(true)

    vi.advanceTimersByTime(450)
    expect(badge.bumped).toBe(false)
  })
})
