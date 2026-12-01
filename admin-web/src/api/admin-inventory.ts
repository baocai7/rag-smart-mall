/**
 * 库存余额、流水与调整请求封装；真实接口和导出的原型演示数据分开定义。
 */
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

/** 服务端库存余额；现存、预占与可用量分别保留，不以商品 stockHint 代替。 */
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
    imageUrl?: string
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

/** 现存量调整增量与读到的库存版本；负增量表达减少，业务约束由服务端判定。 */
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

/** 为本次调用生成候选幂等键；共享 apiClient 的写请求拦截器目前会再次生成并覆盖它。 */
function newIdempotencyKey() {
  return `inv-adj-${crypto.randomUUID().replace(/-/g, '').slice(0, 24)}`
}

export const adminInventoryApi = {
  /** 读取可见仓库；仅将响应中缺失/空的 items 兜底为空数组，请求异常仍向外抛出。 */
  listWarehouses() {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.warehouses)
      .then((payload) => unwrapEnvelope<{ items: WarehouseItem[] }>(payload).items || [])
  },

  /** 按仓库、关键词与分页读取库存余额；没有演示回退。 */
  listInventory(query: AdminInventoryListQuery = {}) {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<InventoryPage>(payload))
  },

  /** 读取指定库存行的变动流水，区别于当前余额。 */
  listLogs(inventoryId: string, page = 1, size = 20) {
    return apiClient
      .get(ADMIN_INVENTORY_ENDPOINTS.logs(inventoryId, page, size))
      .then((payload) => unwrapEnvelope<InventoryLedgerPage>(payload))
  },

  /** 提交库存增量、原因及版本，返回服务端调整结果；本层不自动重试。 */
  adjust(inventoryId: string, body: AdjustInventoryPayload) {
    return apiClient
      .post(ADMIN_INVENTORY_ENDPOINTS.adjust(inventoryId), body, {
        headers: { 'Idempotency-Key': newIdempotencyKey() },
      })
      .then((payload) => unwrapEnvelope<InventoryAdjustmentResult>(payload))
  },
}

/** 原型演示仓库常量，独立于 listWarehouses 的真实响应。 */
export const PROTOTYPE_DEMO_WAREHOUSES: WarehouseItem[] = [
  { id: 'wh-01', code: 'WH-WH', name: '武汉仓', regionCode: '420100', status: 'ACTIVE' },
  { id: 'wh-02', code: 'WH-SH', name: '上海仓', regionCode: '310000', status: 'ACTIVE' },
  { id: 'wh-03', code: 'WH-BJ', name: '北京仓', regionCode: '110000', status: 'ACTIVE' },
]

/** 原型演示库存，数量、SKU、商品图片与版本均为合成展示数据；接口函数不使用它作回退。 */
export const PROTOTYPE_DEMO_INVENTORY: InventoryBalanceItem[] = [
  {
    id: 'inv-01',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓', status: 'ACTIVE' },
    sku: {
      id: 'sku-ath-pro-bk',
      code: 'ATH-PRO-BK',
      status: 'ON_SALE',
      productId: 'prod-headphone1',
      productNo: 'SP20260901-01',
      productTitle: '智听 Pro · 曜石黑标准版',
      imageUrl: 'https://picsum.photos/seed/headphone1/80/80',
    },
    onHandQuantity: 26,
    reservedQuantity: 3,
    availableQuantity: 23,
    version: 18,
    updatedAt: '2026-09-01T15:30:00Z',
  },
  {
    id: 'inv-02',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓', status: 'ACTIVE' },
    sku: {
      id: 'sku-lamp-warm-01',
      code: 'LAMP-WARM-01',
      status: 'ON_SALE',
      productId: 'prod-lamp4',
      productNo: 'SP20260901-04',
      productTitle: '智能香薰灯 · 暖光版',
      imageUrl: 'https://picsum.photos/seed/lamp4/80/80',
    },
    onHandQuantity: 3,
    reservedQuantity: 1,
    availableQuantity: 2,
    version: 7,
    updatedAt: '2026-09-01T14:20:00Z',
  },
  {
    id: 'inv-03',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓', status: 'ACTIVE' },
    sku: {
      id: 'sku-k87-white-3m',
      code: 'K87-WHITE-3M',
      status: 'ON_SALE',
      productId: 'prod-keyboard1',
      productNo: 'SP20260901-02',
      productTitle: 'K87 键盘 · 白轴三模',
      imageUrl: 'https://picsum.photos/seed/keyboard1/80/80',
    },
    onHandQuantity: 52,
    reservedQuantity: 2,
    availableQuantity: 50,
    version: 11,
    updatedAt: '2026-09-01T11:00:00Z',
  },
]
