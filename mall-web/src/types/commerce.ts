export type CartLineIssue = 'OFF_SALE' | 'OUT_OF_STOCK' | null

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

export type Address = {
  id: string
  receiver: string
  phone: string
  province: string
  city: string
  district: string
  detail: string
  isDefault: boolean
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
  addressSnapshot: Omit<Address, 'id' | 'isDefault'>
  items: OrderItem[]
  timeline: TimelineEvent[]
  shipment?: ShipmentInfo
  idempotencyKey: string
  paidAt?: string
  warehouse?: string
  priority?: FulfillmentPriority
}

export type CheckoutPreview = {
  previewToken: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: OrderItem[]
  invalidLines: Array<{ cartLineId: string; message: string }>
}

export type CreateOrderPayload = {
  previewToken: string
  addressId: string
  remark?: string
  idempotencyKey: string
}

export type AfterSaleType = 'REFUND_ONLY' | 'REFUND_RETURN' | 'EXCHANGE'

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
