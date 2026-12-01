export type CartLineIssue = 'OFF_SALE' | 'OUT_OF_STOCK' | null

/** 购物车展示行：金额保留字符串，issue 控制可结算提示；客户端汇总不能替代结算预览。 */
export type CartLine = {
  id: string
  productId: string
  skuId: string
  title: string
  brand: string
  cover: string
  specsText: string
  unitPrice: string
  quantity: number
  selected: boolean
  issue: CartLineIssue
  issueMessage?: string
  stockHint?: number
}

/** List/read model from GET /users/me/addresses (masked). */
export type UserAddress = {
  id: string
  receiverMasked: string
  phoneMasked: string
  provinceCode: string
  cityCode: string
  districtCode: string
  detailMasked: string
  addressLabel: string | null
  isDefault: boolean
}

/** @deprecated Prefer UserAddress; kept as alias during Day 15C migration. */
export type Address = UserAddress

/** Plaintext write model for create/update (never submit masked list fields). */
export type CreateAddressInput = {
  receiver: string
  phone: string
  provinceCode: string
  cityCode: string
  districtCode: string
  detail: string
  addressLabel?: string
  isDefault?: boolean
}

export type UpdateAddressInput = Omit<CreateAddressInput, 'isDefault'>

/** Order-time address snapshot (plaintext demo / historical). */
export type AddressSnapshot = {
  receiver: string
  phone: string
  province: string
  city: string
  district: string
  detail: string
}

export type OrderStatus =
  | 'PENDING_PAYMENT'
  | 'PAID'
  | 'PICKING'
  | 'SHIPPED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'AFTER_SALE'

export type OrderItem = {
  productId: string
  skuId: string
  title: string
  cover: string
  specsText: string
  unitPrice: string
  quantity: number
  amount: string
}

export type TimelineEvent = {
  status: string
  label: string
  at: string
  actor?: string
}

export type ShipmentInfo = {
  company: string
  trackingNo: string
  events: TimelineEvent[]
}

export type FulfillmentPriority = 'HIGH' | 'NORMAL' | 'LOW'

export type Order = {
  id: string
  orderNo: string
  userId: string
  status: OrderStatus
  createdAt: string
  updatedAt: string
  remark: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  addressSnapshot: AddressSnapshot
  items: OrderItem[]
  timeline: TimelineEvent[]
  shipment?: ShipmentInfo
  idempotencyKey: string
  paidAt?: string
  warehouse?: string
  priority?: FulfillmentPriority
}

/** 结算预览承载服务端金额、有效期与无效行；previewToken 是建单依据，ready 兼容旧响应可缺省。 */
export type CheckoutPreview = {
  ready?: boolean
  previewToken: string
  expiresAt?: string
  addressId?: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: OrderItem[]
  invalidLines: Array<{ cartLineId: string; skuId?: string; code?: string; message: string }>
}

export type CreateOrderPayload = {
  previewToken: string
  addressId: string
  remark?: string
  idempotencyKey: string
}

/** Must match mall_after_sale.type until the DB-02 migration enables EXCHANGE. */
export const AFTER_SALE_TYPES = ['RETURN_REFUND', 'REFUND_ONLY'] as const
export type AfterSaleType = (typeof AFTER_SALE_TYPES)[number]

export type AfterSalePayload = {
  type: AfterSaleType
  reason: string
  description: string
  skuIds: string[]
}

export type AfterSaleTicket = {
  ticketNo: string
  order: Order
}

export const ORDER_STATUS_LABEL: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待支付',
  PAID: '已支付',
  PICKING: '拣货中',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  AFTER_SALE: '售后中',
}
