import * as accountDomain from '@/api/domains/account/account.api'
import * as cartDomain from '@/api/domains/cart/cart.api'
import * as orderDomain from '@/api/domains/order/order.api'
import type {
  CartLine,
  CheckoutPreview,
  CreateAddressInput,
  CreateOrderPayload,
  Order,
  OrderStatus,
  UserAddress,
} from '@/types/commerce'

export function cartUserId(authUserId: string | undefined | null) {
  return authUserId || null
}

export const cartApi = {
  list: (_userId: string | null) => cartDomain.listCart(),
  add: (
    _userId: string | null,
    payload: { productId: string; skuId: string; quantity: number },
  ) => cartDomain.addCartItem(payload),
  update: (
    _userId: string | null,
    skuId: string,
    patch: { quantity?: number; selected?: boolean },
  ) => cartDomain.updateCartLine(skuId, patch),
  remove: (_userId: string | null, skuId: string) => cartDomain.removeCartLine(skuId),
  selectAll: (_userId: string | null, selected: boolean) => cartDomain.selectAllCart(selected),
  mergeGuest: (_userId: string) => cartDomain.mergeGuestCart(),
}

export const addressApi = {
  list: (_userId: string) => accountDomain.listAddresses(),
  create: (_userId: string, input: CreateAddressInput) => accountDomain.createAddress(input),
  update: (_userId: string, id: string, input: Omit<CreateAddressInput, 'isDefault'>) =>
    accountDomain.updateAddress(id, input),
  setDefault: (_userId: string, id: string) => accountDomain.setDefaultAddress(id),
  remove: (_userId: string, id: string) => accountDomain.removeAddress(id),
}

export const orderApi = {
  preview: (_userId: string, addressId: string) => orderDomain.previewCheckout(addressId),
  create: (_userId: string, payload: CreateOrderPayload) => orderDomain.createOrder(payload),
  mockPay: (_userId: string, orderId: string, succeed?: boolean) =>
    orderDomain.mockPayOrder(orderId, succeed),
  cancel: (_userId: string, orderId: string) => orderDomain.cancelOrder(orderId),
  confirm: (_userId: string, orderId: string) => orderDomain.confirmOrder(orderId),
  shipDemo: (_userId: string, orderId: string) => orderDomain.shipOrderDemo(orderId),
  list: (_userId: string, status?: OrderStatus | 'ALL') => orderDomain.listOrders(status),
  get: (_userId: string, orderId: string) => orderDomain.getOrder(orderId),
}

export type { CartLine, CheckoutPreview, Order, OrderStatus, UserAddress }
