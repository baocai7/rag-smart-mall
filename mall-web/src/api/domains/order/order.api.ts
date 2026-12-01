import { runtimeConfig } from '@/app/runtime-config'
import { httpClient } from '@/api/http/client'
import { ApiError } from '@/api/http/error'
import type {
  AfterSalePayload,
  AfterSaleTicket,
  CreateOrderPayload,
  Order,
  OrderStatus,
} from './order.types'
import { mapCheckoutPreviewDto, type CheckoutPreviewDto } from './checkout.mapper'
import {
  normalizeOrderDetail,
  normalizeOrderList,
  type OrderDetailDto,
  type OrderPageDto,
  type PaymentDto,
} from './order.mapper'

export {
  listAddresses,
  removeAddress,
  createAddress,
  updateAddress,
  setDefaultAddress,
  saveAddress,
} from '@/api/domains/account/account.api'

function newIdempotencyKey(prefix: string) {
  return `${prefix}-${crypto.randomUUID().replace(/-/g, '').slice(0, 24)}`
}

/** Day23: POST /checkout-previews with addressId. */
export async function previewCheckout(addressId: string) {
  const data = await httpClient.post<CheckoutPreviewDto, CheckoutPreviewDto>(
    '/checkout-previews',
    { addressId },
  )
  return mapCheckoutPreviewDto(data)
}

/** 真实结算只提交预览凭证、地址和备注，幂等键走请求头；前端金额不参与真实建单。 */
export async function createOrder(payload: CreateOrderPayload) {
  // Day24 real contract: Idempotency-Key header + body without client-owned amounts.
  const body = runtimeConfig.VITE_USE_REAL_CHECKOUT_API
    ? {
        previewToken: payload.previewToken,
        addressId: payload.addressId,
        remark: payload.remark,
      }
    : payload
  const data = await httpClient.post<Order | OrderDetailDto, Order | OrderDetailDto>('/orders', body, {
    idempotencyKey: payload.idempotencyKey,
  })
  const order = normalizeOrderDetail(data)
  if (!order) throw new ApiError('建单失败：未返回订单', { code: 'ORDER_CREATE_EMPTY', status: 500, kind: 'contract' })
  return order
}

/** 真实模式仅读取第 0 页、最多 200 条，并丢弃分页外壳；返回值不能当作账号全部历史订单。 */
export async function listOrders(status?: OrderStatus | 'ALL', signal?: AbortSignal) {
  const data = await httpClient.get<Order[] | OrderPageDto, Order[] | OrderPageDto>('/orders', {
    params: {
      ...(status && status !== 'ALL' ? { status } : {}),
      ...(runtimeConfig.VITE_USE_REAL_ORDER_API ? { page: 0, size: 200 } : {}),
    },
    signal,
    cancelPrevious: true,
    requestKey: 'orders:list',
  })
  return normalizeOrderList(data)
}

export async function getOrder(orderId: string, signal?: AbortSignal) {
  const data = await httpClient.get<Order | OrderDetailDto | null, Order | OrderDetailDto | null>(
    `/orders/${encodeURIComponent(orderId)}`,
    { signal },
  )
  return normalizeOrderDetail(data)
}

/**
 * Mock: POST /orders/{id}/mock-pay `{ succeed }` → Order
 * Real Day26: POST /payments/mock-pay `{ orderId, result }` → Payment, then refetch order
 */
export async function mockPayOrder(orderId: string, succeed = true) {
  if (runtimeConfig.VITE_USE_REAL_ORDER_API) {
    const payment = await httpClient.post<PaymentDto, PaymentDto>(
      '/payments/mock-pay',
      {
        orderId,
        result: succeed ? 'SUCCESS' : 'FAILED',
      },
      { idempotencyKey: newIdempotencyKey('pay') },
    )
    if (payment.status !== 'SUCCESS') {
      throw new ApiError(
        payment.status === 'CANCELLED' ? '模拟支付已取消，订单仍待支付' : '模拟支付失败，请重试',
        { code: payment.responseCode || 'MOCK_PAY_FAILED', status: 422, kind: 'http' },
      )
    }
    const order = await getOrder(orderId)
    if (!order) {
      throw new ApiError('支付成功但订单不可读', { code: 'ORDER_MISSING_AFTER_PAY', status: 404, kind: 'http' })
    }
    return order
  }

  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/mock-pay`, {
    succeed,
  })
}

/** 真实接口的动作响应不直接充当完整订单：操作后重新取详情，重读失败仍会向调用方报错。 */
export async function cancelOrder(orderId: string) {
  if (runtimeConfig.VITE_USE_REAL_ORDER_API) {
    await httpClient.post(`/orders/${encodeURIComponent(orderId)}/cancel`, {})
    const order = await getOrder(orderId)
    if (!order) {
      throw new ApiError('取消成功但订单不可读', { code: 'ORDER_MISSING_AFTER_CANCEL', status: 404, kind: 'http' })
    }
    return order
  }
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/cancel`)
}

export async function confirmOrder(orderId: string) {
  if (runtimeConfig.VITE_USE_REAL_ORDER_API) {
    await httpClient.post(`/orders/${encodeURIComponent(orderId)}/confirm`, {})
    const order = await getOrder(orderId)
    if (!order) {
      throw new ApiError('确认收货成功但订单不可读', {
        code: 'ORDER_MISSING_AFTER_CONFIRM',
        status: 404,
        kind: 'http',
      })
    }
    return order
  }
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/confirm`)
}

/** 演示发货仅走 Mock 请求；真实订单开关开启时直接拒绝，不发送发货请求。 */
export function shipOrderDemo(orderId: string) {
  if (runtimeConfig.VITE_USE_REAL_ORDER_API) {
    return Promise.reject(
      new ApiError('真实订单请在管理端发货，C 端演示发货已关闭', {
        code: 'SHIP_DEMO_NOT_OPEN',
        status: 501,
        kind: 'http',
      }),
    )
  }
  return httpClient.post<Order, Order>(`/orders/${encodeURIComponent(orderId)}/ship-demo`)
}

/** 当前真实订单分支未接入售后，主动返回未开放错误；此函数存在不代表服务端能力已接通。 */
export function applyAfterSale(orderId: string, payload: AfterSalePayload) {
  if (runtimeConfig.VITE_USE_REAL_ORDER_API) {
    return Promise.reject(
      new ApiError('售后接口尚未开放（P1）', { code: 'AFTER_SALE_NOT_OPEN', status: 501, kind: 'http' }),
    )
  }
  return httpClient.post<AfterSaleTicket, AfterSaleTicket>(
    `/orders/${encodeURIComponent(orderId)}/after-sale`,
    payload,
  )
}
