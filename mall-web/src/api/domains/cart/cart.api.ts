import { runtimeConfig } from '@/app/runtime-config'
import { httpClient } from '@/api/http/client'
import type { CartLine } from './cart.types'
import { normalizeCartPayload, type CartSnapshotDto } from './cart.mapper'

type CartPayload = CartLine[] | CartSnapshotDto

async function asLines(data: CartPayload) {
  return normalizeCartPayload(data)
}

export async function listCart(signal?: AbortSignal) {
  const data = await httpClient.get<CartPayload, CartPayload>('/cart', { signal })
  return asLines(data)
}

export async function addCartItem(payload: { productId: string; skuId: string; quantity: number }) {
  // Real Day21 contract rejects unknown fields; mock still accepts productId for demo SKUs.
  const body = runtimeConfig.VITE_USE_REAL_CART_API
    ? { skuId: payload.skuId, quantity: payload.quantity }
    : payload
  const data = await httpClient.post<CartPayload, CartPayload>('/cart/items', body)
  return asLines(data)
}

export async function updateCartLine(
  skuId: string,
  patch: { quantity?: number; selected?: boolean },
) {
  const data = await httpClient.patch<CartPayload, CartPayload>(
    `/cart/items/${encodeURIComponent(skuId)}`,
    patch,
  )
  return asLines(data)
}

export async function removeCartLine(skuId: string) {
  const data = await httpClient.delete<CartPayload, CartPayload>(
    `/cart/items/${encodeURIComponent(skuId)}`,
  )
  return asLines(data)
}

export async function selectAllCart(selected: boolean) {
  if (runtimeConfig.VITE_USE_REAL_CART_API) {
    // No select-all endpoint yet — fan out PATCH by skuId (skip re-selecting invalid lines).
    let lines = await listCart()
    for (const line of [...lines]) {
      if (line.selected === selected) continue
      if (selected && line.issue) continue
      lines = await updateCartLine(line.skuId, { selected })
    }
    return lines
  }
  const data = await httpClient.post<CartPayload, CartPayload>('/cart/select-all', { selected })
  return asLines(data)
}

export async function mergeGuestCart() {
  if (runtimeConfig.VITE_USE_REAL_CART_API) {
    // Guest merge remains P1 on the backend; return the authenticated cart as-is.
    return listCart()
  }
  const data = await httpClient.post<CartPayload, CartPayload>('/cart/merge')
  return asLines(data)
}
