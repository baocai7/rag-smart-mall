import {
  dbAddCart,
  dbCancelOrder,
  dbConfirmReceive,
  dbCreateOrder,
  dbDeleteAddress,
  dbGetCart,
  dbGetOrder,
  dbListAddresses,
  dbListOrders,
  dbMergeGuestCart,
  dbMockPay,
  dbPreviewCheckout,
  dbRemoveCartLine,
  dbSaveAddress,
  dbSelectAll,
  dbShipOrder,
  dbUpdateCartLine,
} from '@/mocks/commerce-db'
import type {
  Address,
  CartLine,
  CheckoutPreview,
  CreateOrderPayload,
  Order,
  OrderStatus,
} from '@/types/commerce'

export function cartUserId(authUserId: string | undefined | null) {
  return authUserId || null
}

export const cartApi = {
  list: (userId: string | null) => dbGetCart(userId),
  add: (
    userId: string | null,
    payload: { productId: string; skuId: string; quantity: number },
  ) => dbAddCart(userId, payload),
  update: (
    userId: string | null,
    lineId: string,
    patch: { quantity?: number; selected?: boolean },
  ) => dbUpdateCartLine(userId, lineId, patch),
  remove: (userId: string | null, lineId: string) => dbRemoveCartLine(userId, lineId),
  selectAll: (userId: string | null, selected: boolean) => dbSelectAll(userId, selected),
  mergeGuest: (userId: string) => dbMergeGuestCart(userId),
}

export const addressApi = {
  list: (userId: string) => dbListAddresses(userId),
  save: (userId: string, input: Omit<Address, 'id'> & { id?: string }) =>
    dbSaveAddress(userId, input),
  remove: (userId: string, id: string) => dbDeleteAddress(userId, id),
}

export const orderApi = {
  preview: (userId: string) => dbPreviewCheckout(userId),
  create: (userId: string, payload: CreateOrderPayload) => dbCreateOrder(userId, payload),
  mockPay: (userId: string, orderId: string, succeed?: boolean) =>
    dbMockPay(userId, orderId, succeed),
  cancel: (userId: string, orderId: string) => dbCancelOrder(userId, orderId),
  confirm: (userId: string, orderId: string) => dbConfirmReceive(userId, orderId),
  shipDemo: (userId: string, orderId: string) => dbShipOrder(userId, orderId),
  list: (userId: string, status?: OrderStatus | 'ALL') => dbListOrders(userId, status),
  get: (userId: string, orderId: string) => dbGetOrder(userId, orderId),
}

export type { CartLine, Address, CheckoutPreview, Order, OrderStatus }
