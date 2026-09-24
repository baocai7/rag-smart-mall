import { httpClient } from '@/api/http/client'
import type {
  AfterSalePayload,
  AfterSaleTicket,
  CheckoutPreview,
  CreateOrderPayload,
  Order,
  OrderStatus,
} from './order.types'

export {
  listAddresses,
  removeAddress,
  createAddress,
  updateAddress,
  setDefaultAddress,
  saveAddress,
} from '@/api/domains/account/account.api'


export function previewCheckout() {
  return httpClient.post<CheckoutPreview, CheckoutPreview>('/orders/preview')
}

export function createOrder(payload: CreateOrderPayload) {
  return httpClient.post<Order, Order>('/orders', payload, {
    idempotencyKey: payload.idempotencyKey,
  })
}

export function listOrders(status?: OrderStatus | 'ALL', signal?: AbortSignal) {
  return httpClient.get<Order[], Order[]>('/orders', {
    params: status && status !== 'ALL' ? { status } : undefined,
    signal,
    cancelPrevious: true,
    requestKey: 'orders:list',
  })
}

export function getOrder(orderId: string, signal?: AbortSignal) {
  return httpClient.get<Order | null, Order | null>(`/orders/${encodeURIComponent(orderId)}`, {
    signal,
  })
}

export function mockPayOrder(orderId: string, succeed = true) {
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/mock-pay`, {
    succeed,
  })
}

export function cancelOrder(orderId: string) {
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/cancel`)
}

export function confirmOrder(orderId: string) {
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/confirm`)
}

export function shipOrderDemo(orderId: string) {
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/ship-demo`)
}

export function applyAfterSale(orderId: string, payload: AfterSalePayload) {
  return httpClient.post<AfterSaleTicket, AfterSaleTicket>(
    `/orders/${encodeURIComponent(orderId)}/after-sale`,
    payload,
  )
}
