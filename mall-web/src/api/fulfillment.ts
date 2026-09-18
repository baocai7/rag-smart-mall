import {
  dbListFulfillmentQueue,
  dbShipOrder,
  dbStartPicking,
  ensureFulfillmentDemoOrders,
  type FulfillmentQuery,
  type ShipOrderInput,
} from '@/mocks/commerce-db'
import { adjustInventory, listInventory } from '@/mocks/fulfillment-db'

export async function listFulfillmentQueue(query: FulfillmentQuery = {}) {
  ensureFulfillmentDemoOrders()
  return dbListFulfillmentQueue(query)
}

export async function startPicking(orderId: string) {
  return dbStartPicking(orderId)
}

export async function shipOrder(orderId: string, input: ShipOrderInput) {
  return dbShipOrder(null, orderId, input)
}

export { listInventory, adjustInventory }
export type { FulfillmentQuery, ShipOrderInput }
