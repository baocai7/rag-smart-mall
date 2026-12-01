import { runtimeConfig } from '@/app/runtime-config'
import { httpClient } from '@/api/http/client'
import type { CartLine } from './cart.types'
import { normalizeCartPayload, type CartSnapshotDto } from './cart.mapper'

type CartPayload = CartLine[] | CartSnapshotDto

/** 兼容 Mock 行数组与接口快照；所有写操作也用返回快照刷新页面，不在客户端推算结果。 */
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

/** 真实模式按 SKU 逐条更新，非原子批量操作；中途失败会向上抛出，已完成的更新不会回滚。 */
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

/** 真实模式仅重读登录购物车，不执行游客合并；Mock 模式才提交合并请求。 */
export async function mergeGuestCart() {
  if (runtimeConfig.VITE_USE_REAL_CART_API) {
    // Guest merge remains P1 on the backend; return the authenticated cart as-is.
    return listCart()
  }
  const data = await httpClient.post<CartPayload, CartPayload>('/cart/merge')
  return asLines(data)
}
