import apiClient from './apiClient'
import { ADMIN_INVENTORY_ENDPOINTS } from './endpoints'
import type { AdminInventoryListQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface WarehouseItem {
  id: string
  code: string
  name: string
  regionCode: string
  status: string
}

export interface InventoryBalanceItem {
  id: string
  warehouse: { id: string; code: string; name: string; status: string }
  sku: {
    id: string
    code: string
    status: string
    productId: string
    productNo: string
    productTitle: string
  }
  onHandQuantity: number
  reservedQuantity: number
  availableQuantity: number
  version: number
  updatedAt: string
}

export interface InventoryPage {
  items: InventoryBalanceItem[]
  total: number
  page: number
  size: number
}

export interface InventoryLedgerItem {
  id: string
  orderId: string | null
  businessType: string
  deltaOnHand: number
  deltaReserved: number
  beforeOnHand: number
  afterOnHand: number
  beforeReserved: number
  afterReserved: number
  reason: string | null
  actorUserId: string | null
  traceId: string | null
  createdAt: string
}

export interface InventoryLedgerPage {
  inventoryId: string
  items: InventoryLedgerItem[]
  total: number
  page: number
  size: number
}

export interface AdjustInventoryPayload {
  deltaOnHand: number
  version: number
  reason: string
}

export interface InventoryAdjustmentResult {
  ledgerId: string
  inventoryId: string
  deltaOnHand: number
  beforeOnHand: number
  afterOnHand: number
  reservedQuantity: number
  version: number
  reason: string
  actorUserId: string
  traceId: string
  createdAt: string
}

function newIdempotencyKey() {
  return `inv-adj-${crypto.randomUUID().replace(/-/g, '').slice(0, 24)}`
}

export const adminInventoryApi = {
  listWarehouses() {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.warehouses)
      .then((payload) => unwrapEnvelope<{ items: WarehouseItem[] }>(payload).items || [])
  },

  listInventory(query: AdminInventoryListQuery = {}) {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<InventoryPage>(payload))
  },

  listLogs(inventoryId: string, page = 1, size = 20) {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.logs(inventoryId, page, size))
      .then((payload) => unwrapEnvelope<InventoryLedgerPage>(payload))
  },

  adjust(inventoryId: string, body: AdjustInventoryPayload) {
    return apiClient
      .post(ADMIN_INVENTORY_ENDPOINTS.adjust(inventoryId), body, {
        headers: { 'Idempotency-Key': newIdempotencyKey() },
      })
      .then((payload) => unwrapEnvelope<InventoryAdjustmentResult>(payload))
  },
}
