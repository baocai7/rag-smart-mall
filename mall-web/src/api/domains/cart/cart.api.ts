import { httpClient } from '@/api/http/client'
import type { CartLine } from './cart.types'

export function listCart(signal?: AbortSignal) {
  return httpClient.get<CartLine[], CartLine[]>('/cart', { signal })
}

export function addCartItem(payload: { productId: string; skuId: string; quantity: number }) {
  return httpClient.post<CartLine[], CartLine[]>('/cart/items', payload)
}

export function updateCartLine(lineId: string, patch: { quantity?: number; selected?: boolean }) {
  return httpClient.patch<CartLine[], CartLine[]>(`/cart/items/${encodeURIComponent(lineId)}`, patch)
}

export function removeCartLine(lineId: string) {
  return httpClient.delete<CartLine[], CartLine[]>(`/cart/items/${encodeURIComponent(lineId)}`)
}

export function selectAllCart(selected: boolean) {
  return httpClient.post<CartLine[], CartLine[]>('/cart/select-all', { selected })
}

export function mergeGuestCart() {
  return httpClient.post<CartLine[], CartLine[]>('/cart/merge')
}
