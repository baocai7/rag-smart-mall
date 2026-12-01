/**
 * 订单履约请求、领取后跳转上下文与原型数据模型。
 * 前半部分通过 apiClient 请求服务端，INITIAL_EXCEPTIONS/INITIAL_RETURNS 仅为合成演示记录。
 */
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
  totalAmount?: string
  hasException?: boolean
  exceptionId?: string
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
    imageUrl?: string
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

/** 提交承运商、运单与发货单版本；version 是发货单版本，不是订单版本。 */
export interface ShipFulfillmentPayload {
  carrierCode: string
  carrierName: string
  trackingNo: string
  version: number
}

/** 服务端返回的发货及库存变化结果；前端不自行计算或落库扣减。 */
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

/** 在当前标签页的 sessionStorage 保存领取后的跳转上下文；不是服务端发货单查询。 */
export function savePendingShipment(ctx: PendingShipmentContext) {
  sessionStorage.setItem(PENDING_KEY, JSON.stringify(ctx))
}

/** 读取跳转上下文；存储/JSON 解析失败返回 null，仅做类型断言而不校验字段。 */
export function readPendingShipment(): PendingShipmentContext | null {
  try {
    const raw = sessionStorage.getItem(PENDING_KEY)
    if (!raw) return null
    return JSON.parse(raw) as PendingShipmentContext
  } catch {
    return null
  }
}

/** 清除当前标签页的跳转上下文，不撤销服务端领取或发货。 */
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

/** 前端固定承运商选项，不是实时承运商目录或物流轨迹。 */
export const CARRIERS: ReadonlyArray<{ code: string; name: string }> = [
  { code: 'SF', name: '顺丰速运' },
  { code: 'ZTO', name: '中通快递' },
  { code: 'JD', name: '京东物流' },
  { code: 'EMS', name: '邮政 EMS' },
]

export const adminFulfillmentApi = {
  /** 读取订单与仓库组成的待履约分页队列。 */
  listOrders(query: AdminFulfillmentQueueQuery = {}) {
    return apiClient
      .get(ADMIN_FULFILLMENT_ENDPOINTS.listOrders(query))
      .then((payload) => unwrapEnvelope<FulfillmentQueuePage>(payload))
  },

  /** 按订单和仓库请求领取，返回后续发货所需的 shipmentId 等信息。 */
  claim(orderId: string, warehouseId: string) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.claim(orderId, warehouseId))
      .then((payload) => unwrapEnvelope<FulfillmentClaimResult>(payload))
  },

  /** 提交发货，实际订单流转与库存变更由服务端执行并返回。 */
  ship(shipmentId: string, body: ShipFulfillmentPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.ship(shipmentId), body)
      .then((payload) => unwrapEnvelope<FulfillmentShipResult>(payload))
  },

  /** 向目标发货单追加物流事件；是否可见由请求中的 visibleToUser 表达。 */
  appendEvent(shipmentId: string, body: AppendShipmentEventPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.appendEvent(shipmentId), body)
      .then((payload) => unwrapEnvelope<ShipmentEventResult>(payload))
  },

  /** 调用服务端 mock-events 接口，仍会发出写请求，不是浏览器内的本地模拟。 */
  appendMockEvent(shipmentId: string, body: AppendShipmentEventPayload) {
    return apiClient
      .post(ADMIN_FULFILLMENT_ENDPOINTS.appendMockEvent(shipmentId), body)
      .then((payload) => unwrapEnvelope<ShipmentEventResult>(payload))
  },
}

// ======================== B12 异常订单领域模型 ========================

export type ExceptionType = 'OUT_OF_STOCK' | 'LOGISTICS_ERROR' | 'ADDRESS_ERROR'
export type ExceptionStatus = 'OPEN' | 'PAUSED' | 'RESOLVED'

export interface OrderExceptionItem {
  id: string
  exceptionNo: string
  orderId: string
  orderNo: string
  title: string
  description: string
  type: ExceptionType
  status: ExceptionStatus
  pausedDays?: number
  resolvedNote?: string
  resolvedAt?: string
  createdAt: string
  updatedAt: string
}

/** 异常订单原型的合成初始记录，不由上面的履约队列接口返回。 */
export const INITIAL_EXCEPTIONS: OrderExceptionItem[] = [
  {
    id: 'ex-01',
    exceptionNo: 'EX20260901001',
    orderId: 'ord-1001',
    orderNo: 'ZG2026090100004',
    title: '缺货异常 · ZG2026090100004',
    description: '智能香薰灯 ×1 · 支付成功但可用库存不足（仅剩 2 件，锁定 1 件）',
    type: 'OUT_OF_STOCK',
    status: 'OPEN',
    createdAt: '2026-09-01T09:12:00Z',
    updatedAt: '2026-09-01T09:12:00Z',
  },
  {
    id: 'ex-02',
    exceptionNo: 'EX20260830002',
    orderId: 'ord-1002',
    orderNo: 'ZG2026083000012',
    title: '物流异常 · JD7712000119',
    description: '连续 2 次派送失败：联系不上收件人 · 订单 ZG2026083000012',
    type: 'LOGISTICS_ERROR',
    status: 'OPEN',
    createdAt: '2026-08-30T14:30:00Z',
    updatedAt: '2026-08-30T14:30:00Z',
  },
  {
    id: 'ex-03',
    exceptionNo: 'EX20260828003',
    orderId: 'ord-1003',
    orderNo: 'ZG2026082800009',
    title: '地址异常 · ZG2026082800009',
    description: '收货地址不完整，已短信联系买家，等待回复（挂起 2 天）',
    type: 'ADDRESS_ERROR',
    status: 'PAUSED',
    pausedDays: 2,
    createdAt: '2026-08-28T11:00:00Z',
    updatedAt: '2026-08-28T16:00:00Z',
  },
  {
    id: 'ex-04',
    exceptionNo: 'EX20260825004',
    orderId: 'ord-1004',
    orderNo: 'ZG2026082500003',
    title: '缺货退款解决 · ZG2026082500003',
    description: '原装快充线 ×2 · 经买家同意已换发高配版并赠送运费险',
    type: 'OUT_OF_STOCK',
    status: 'RESOLVED',
    resolvedNote: '协商一致完成换发',
    resolvedAt: '2026-08-25T18:00:00Z',
    createdAt: '2026-08-25T10:00:00Z',
    updatedAt: '2026-08-25T18:00:00Z',
  },
]

// ======================== B13 退货入库领域模型 ========================

export type ReturnAuditStatus = 'PENDING_AUDIT' | 'AUDIT_APPROVED' | 'AUDIT_REJECTED'
export type ReturnInboundStatus = 'NOT_ALLOWED' | 'PENDING_STORAGE' | 'STORED'
export type InspectionResult = 'INTACT_RESALE' | 'PACKAGE_DAMAGED' | 'ITEM_DAMAGED_LOSS'

export interface ReturnReceiptItem {
  id: string
  afterSaleNo: string
  orderNo: string
  productTitle: string
  productImage: string
  quantity: number
  reason: string
  auditStatus: ReturnAuditStatus
  trackingNo: string
  inboundStatus: ReturnInboundStatus
  inspectionResult?: InspectionResult
  storageLocation?: string
  storedAt?: string
}

/** 退货入库原型的合成初始记录，不代表售后审核或实际入库凭据。 */
export const INITIAL_RETURNS: ReturnReceiptItem[] = [
  {
    id: 'ret-01',
    afterSaleNo: 'AS20260830-1024',
    orderNo: 'ZG2026082800101',
    productTitle: '声湃便携蓝牙音箱 ×1',
    productImage: 'https://picsum.photos/seed/speaker8/80/80',
    quantity: 1,
    reason: '七天无理由',
    auditStatus: 'PENDING_AUDIT',
    trackingNo: '—',
    inboundStatus: 'NOT_ALLOWED',
  },
  {
    id: 'ret-02',
    afterSaleNo: 'AS20260828-0096',
    orderNo: 'ZG2026082600203',
    productTitle: '云雀真无线耳机 ×1',
    productImage: 'https://picsum.photos/seed/earbuds9/80/80',
    quantity: 1,
    reason: '质量问题',
    auditStatus: 'AUDIT_APPROVED',
    trackingNo: 'SF9912003 · 运输中',
    inboundStatus: 'PENDING_STORAGE',
  },
  {
    id: 'ret-03',
    afterSaleNo: 'AS20260820-0051',
    orderNo: 'ZG2026081800042',
    productTitle: '显示器支架臂 ×1',
    productImage: 'https://picsum.photos/seed/stand7/80/80',
    quantity: 1,
    reason: '少发配件',
    auditStatus: 'AUDIT_APPROVED',
    trackingNo: 'ZT8820011 · 已签收',
    inboundStatus: 'STORED',
    inspectionResult: 'INTACT_RESALE',
    storageLocation: 'A-03-12',
    storedAt: '2026-08-20T16:30:00Z',
  },
]

