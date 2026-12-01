/**
 * @module api/fulfillment
 * 后台履约与库存管理 API 入口，封装待发货队列查询、拣货、发货以及库存调整等演示接口。
 */
import {
  dbListFulfillmentQueue,
  dbShipOrder,
  dbStartPicking,
  ensureFulfillmentDemoOrders,
  type FulfillmentQuery,
  type ShipOrderInput,
} from '@/mocks/commerce-db'
import { adjustInventory, listInventory } from '@/mocks/fulfillment-db'

/**
 * 查询后台履约待处理订单队列（调用前会自动确保演示订单数据存在）。
 *
 * @param query 队列筛选与分页查询条件
 * @returns 履约订单队列数据 Promise
 */
export async function listFulfillmentQueue(query: FulfillmentQuery = {}) {
  ensureFulfillmentDemoOrders()
  return dbListFulfillmentQueue(query)
}

/**
 * 将指定订单标记为“开始拣货”状态。
 *
 * @param orderId 订单 ID
 * @returns 更新后的履约订单状态 Promise
 */
export async function startPicking(orderId: string) {
  return dbStartPicking(orderId)
}

/**
 * 为指定订单办理发货并录入物流信息。
 *
 * @param orderId 订单 ID
 * @param input 发货参数（物流公司、运单号等）
 * @returns 更新后的订单信息 Promise
 */
export async function shipOrder(orderId: string, input: ShipOrderInput) {
  return dbShipOrder(null, orderId, input)
}

export { listInventory, adjustInventory }
export type { FulfillmentQuery, ShipOrderInput }
