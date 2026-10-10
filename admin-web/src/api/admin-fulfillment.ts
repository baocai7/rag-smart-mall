import apiClient from './apiClient'
import { ADMIN_FULFILLMENT_ENDPOINTS } from './endpoints'
import type { AdminFulfillmentQueueQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 队列行（订单 + 仓库） */
export interface FulfillmentQueueItem {
  orderId: string
  orderNo: string
  status: string
  paidAt: string
  createdAt: string
  version: number
  warehouse: { id: string; code: string; name: string }
  recipient: {
    receiver: string
    phone: string
    provinceCode: string
    cityCode: string
    districtCode: string
    detail: string
  }
  lines: Array<{
    orderItemId: string
    skuId: string
    skuCode: string
    title: string
    specJson: string
    orderedQuantity: number
    remainingQuantity: number
  }>
}

export interface FulfillmentQueuePage {
  items: FulfillmentQueueItem[]
  total: number
  page: number
  size: number
}

export interface FulfillmentClaimResult {
  shipmentId: string
  shipmentNo: string
  shipmentStatus: string
  orderId: string
  orderStatus: string
  orderVersion: number
  warehouseId: string
  claimedAt: string
  lines: Array<{ orderItemId: string; quantity: number }>
}

export interface ShipFulfillmentPayload {
  carrierCode: string
  carrierName: string
  trackingNo: string
  version: number
}

export interface FulfillmentShipResult {
  shipmentId: string
  shipmentStatus: string
  shipmentVersion: number
  orderId: string
  orderStatus: string
  orderVersion: number
  warehouseId: string
  carrierCode: string
  carrierName: string
  trackingNo: string
  shippedAt: string
  inventoryChanges: Array<{
    skuId: string
    quantity: number
    beforeOnHand: number
    afterOnHand: number
    beforeReserved: number
    afterReserved: number
    version: number
  }>
}

export interface AppendShipmentEventPayload {
  eventType: 'PICKED' | 'SHIPPED' | 'TRANSIT' | 'DELIVERED' | 'EXCEPTION'
  eventTime: string
  location?: string
  description: string
  visibleToUser: boolean
}

export interface ShipmentEventResult {
  eventId: string
  shipmentId: string
  eventType: string
  eventTime: string
  location: string | null
  description: string
  visibleToUser: boolean
  source?: string
  replayed?: boolean
}

/** 领取后跳转发货页携带的上下文（新建发货单 version 从 0 起） */
export interface PendingShipmentContext {
  shipmentId: string
  shipmentNo: string
  orderId: string
  orderNo: string
  warehouseId: string
  warehouseName?: string
  /** 发货乐观锁，领取后首次发货为 0 */
  shipmentVersion: number
}

const PENDING_KEY = 'admin.fulfillment.pendingShipment'

export function savePendingShipment(ctx: PendingShipmentContext) {
  sessionStorage.setItem(PENDING_KEY, JSON.stringify(ctx))
}

export function readPendingShipment(): PendingShipmentContext | null {
  try {
    const raw = sessionStorage.getItem(PENDING_KEY)
    if (!raw) return null
    return JSON.parse(raw) as PendingShipmentContext
  } catch {
    return null
  }
}

export function clearPendingShipment() {
  sessionStorage.removeItem(PENDING_KEY)
}

export const QUEUE_STATUS_LABELS: Readonly<Record<string, string>> = {
  PAID: '待拣货',
  PICKING: '拣货中',
}

export function queueStatusLabel(status: string) {
  return QUEUE_STATUS_LABELS[status] ?? status
}

export const CARRIERS: ReadonlyArray<{ code: string; name: string }> = [
  { code: 'SF', name: '顺丰速运' },
  { code: 'ZTO', name: '中通快递' },
  { code: 'JD', name: '京东物流' },
  { code: 'EMS', name: '邮政 EMS' },
]

export const adminFulfillmentApi = {
  listOrders(query: AdminFulfillmentQueueQuery = {}) {
    return apiClient
      .get(ADMIN_FULFILLMENT_ENDPOINTS.listOrders(query))
      .then((payload) => unwrapEnvelope<FulfillmentQueuePage>(payload))
  },

  claim(orderId: string, warehouseId: string) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.claim(orderId, warehouseId))
      .then((payload) => unwrapEnvelope<FulfillmentClaimResult>(payload))
  },

  ship(shipmentId: string, body: ShipFulfillmentPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.ship(shipmentId), body)
      .then((payload) => unwrapEnvelope<FulfillmentShipResult>(payload))
  },

  appendEvent(shipmentId: string, body: AppendShipmentEventPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.appendEvent(shipmentId), body)
      .then((payload) => unwrapEnvelope<ShipmentEventResult>(payload))
  },

  appendMockEvent(shipmentId: string, body: AppendShipmentEventPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.appendMockEvent(shipmentId), body)
      .then((payload) => unwrapEnvelope<ShipmentEventResult>(payload))
  },
}
