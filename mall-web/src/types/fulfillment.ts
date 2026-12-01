/** 履约页面共享的库存行与调整模型；字段描述库存快照，真实或演示来源须由调用接口决定。 */
export type InventoryRow = {
  skuId: string
  skuCode: string
  productId: string
  productTitle: string
  specsText: string
  onHand: number
  reserved: number
  available: number
  warehouse: string
  updatedAt: string
}

export type InventoryAdjustInput = {
  skuId: string
  delta: number
  reason: string
}

export type InventoryAdjustResult = {
  before: { onHand: number; reserved: number; available: number }
  after: { onHand: number; reserved: number; available: number }
  row: InventoryRow
}

export const PRIORITY_LABEL = {
  HIGH: '高',
  NORMAL: '普通',
  LOW: '低',
} as const

/** 发货表单的静态选项，包含演示承运商；不代表已对接这些物流公司的查询服务。 */
export const CARRIERS = ['智购演示快递', '顺丰速运', '中通快递', '圆通速递', '韵达快递'] as const
