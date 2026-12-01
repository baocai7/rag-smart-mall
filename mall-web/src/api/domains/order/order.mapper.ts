import type {
  AddressSnapshot,
  Order,
  OrderItem,
  OrderStatus,
  ShipmentInfo,
  TimelineEvent,
} from '@/types/commerce'

/** Backend Day25 list item (`GET /orders` page items). */
export type OrderSummaryDto = {
  id: string
  orderNo: string
  status: string
  createdAt: string
  updatedAt: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: OrderItemDto[]
}

/** Backend Day25 detail / Day24 create (`GET/POST /orders`). */
export type OrderDetailDto = {
  id: string
  orderNo: string
  userId: string
  status: string
  createdAt: string
  updatedAt: string
  remark: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  addressSnapshot: AddressSnapshot
  items: OrderItemDto[]
  timeline: TimelineEventDto[]
  shipment?: ShipmentDto | null
  idempotencyKey: string
  paidAt?: string | null
}

export type OrderItemDto = {
  productId: string
  skuId: string
  title: string
  cover: string
  specsText: string
  unitPrice: string
  quantity: number
  amount: string
}

export type TimelineEventDto = {
  status: string
  label: string
  at: string
  actor?: string
}

export type ShipmentDto = {
  company: string
  trackingNo: string
  events: TimelineEventDto[]
}

/** Backend Day25 page envelope. */
export type OrderPageDto = {
  items: OrderSummaryDto[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/** Backend Day26 mock payment. */
export type PaymentDto = {
  id: string
  paymentNo: string
  orderId: string
  method: string
  status: string
  amount: string
  externalTxnNo: string
  responseCode: string
  paidAt: string | null
  createdAt: string
  updatedAt: string
}

/** Backend Day27 cancel / confirm summary. */
export type OrderActionDto = {
  orderId: string
  status: string
  version: number
  cancelReason: string | null
  completedAt: string | null
}

const EMPTY_ADDRESS: AddressSnapshot = {
  receiver: '',
  phone: '',
  province: '',
  city: '',
  district: '',
  detail: '',
}

/** 这里只做 TypeScript 类型断言，没有运行时状态白名单校验。 */
function asStatus(value: string): OrderStatus {
  return value as OrderStatus
}

function mapItem(item: OrderItemDto): OrderItem {
  return {
    productId: item.productId,
    skuId: item.skuId,
    title: item.title,
    cover: item.cover || '',
    specsText: item.specsText || '',
    unitPrice: item.unitPrice,
    quantity: item.quantity,
    amount: item.amount,
  }
}

function mapTimeline(events: TimelineEventDto[] | null | undefined): TimelineEvent[] {
  return (events ?? []).map((event) => ({
    status: event.status,
    label: event.label,
    at: event.at,
    actor: event.actor,
  }))
}

function mapShipment(shipment: ShipmentDto | null | undefined): ShipmentInfo | undefined {
  if (!shipment) return undefined
  const company = (shipment.company || '').trim()
  const trackingNo = (shipment.trackingNo || '').trim()
  // Day30B：未发货或无可视事件时后端返回 null；防御空壳对象，避免详情页假运单头。
  if (!company && !trackingNo) return undefined
  return {
    company,
    trackingNo,
    events: mapTimeline(shipment.events),
  }
}

/** 列表缺少的地址、时间线等以空占位补齐统一类型；展示详情时仍应单独读取详情接口。 */
export function mapOrderSummaryDto(dto: OrderSummaryDto): Order {
  return {
    id: dto.id,
    orderNo: dto.orderNo,
    userId: '',
    status: asStatus(dto.status),
    createdAt: dto.createdAt,
    updatedAt: dto.updatedAt,
    remark: '',
    goodsAmount: dto.goodsAmount,
    freightAmount: dto.freightAmount,
    payAmount: dto.payAmount,
    addressSnapshot: EMPTY_ADDRESS,
    items: (dto.items ?? []).map(mapItem),
    timeline: [],
    idempotencyKey: '',
  }
}

/** 金额沿用接口字符串；支付时间优先取 paidAt，缺失时从订单时间线寻找 PAID 节点。 */
export function mapOrderDetailDto(dto: OrderDetailDto): Order {
  const paidAt =
    dto.paidAt ||
    mapTimeline(dto.timeline).find((event) => event.status === 'PAID')?.at ||
    undefined
  return {
    id: dto.id,
    orderNo: dto.orderNo,
    userId: dto.userId,
    status: asStatus(dto.status),
    createdAt: dto.createdAt,
    updatedAt: dto.updatedAt,
    remark: dto.remark || '',
    goodsAmount: dto.goodsAmount,
    freightAmount: dto.freightAmount,
    payAmount: dto.payAmount,
    addressSnapshot: dto.addressSnapshot,
    items: (dto.items ?? []).map(mapItem),
    timeline: mapTimeline(dto.timeline),
    shipment: mapShipment(dto.shipment),
    idempotencyKey: dto.idempotencyKey || '',
    paidAt,
  }
}

/** Accept mock `Order[]` or backend Day25 `OrderPageDto`. */
export function normalizeOrderList(data: Order[] | OrderPageDto): Order[] {
  if (Array.isArray(data)) return data
  return (data.items ?? []).map(mapOrderSummaryDto)
}

/** Accept mock `Order` or backend Day24/25 detail DTO. */
export function normalizeOrderDetail(data: Order | OrderDetailDto | null): Order | null {
  if (!data) return null
  return mapOrderDetailDto(data as OrderDetailDto)
}
