/**
 * 履约页面的静态演示上下文、运单事件与待领取队列，不是服务端实时库存或订单。
 * 演示 ID 被页面用于分流本地模拟操作；这些常量只供展示，不作为真实物流凭据。
 */
export interface WaybillEventItem {
  trackingNo: string
  orderNo: string
  orderId?: string
  carrierCode: string
  carrierName: string
  latestEvent: string
  eventTime: string
  status: 'TRANSIT' | 'DELIVERED' | 'EXCEPTION' | string
  hasWarning?: boolean
  warningDetail?: string
}

export const PROTOTYPE_DEMO_SHIPMENT = {
  shipmentId: 'ship-demo-05',
  shipmentNo: 'FH2026090100005',
  orderId: 'ord-demo-05',
  orderNo: 'ZG2026090100005',
  warehouseId: 'wh-01',
  shipmentVersion: 0,
  status: 'PICKING',
}

// 事件时间、异常说明和订单信息均为固定示例，不是承运商轨迹回调。
export const PROTOTYPE_WAYBILL_EVENTS: WaybillEventItem[] = [
  {
    trackingNo: 'SF1024888666',
    orderNo: 'ZG2026090100001',
    orderId: 'ord-demo-01',
    carrierCode: 'SF',
    carrierName: '顺丰',
    latestEvent: '到达武汉转运中心',
    eventTime: '18:40',
    status: 'TRANSIT',
  },
  {
    trackingNo: 'ZT8823110002',
    orderNo: 'ZG2026083100018',
    orderId: 'ord-demo-02',
    carrierCode: 'ZTO',
    carrierName: '中通',
    latestEvent: '已签收',
    eventTime: '09-01 12:20',
    status: 'DELIVERED',
  },
  {
    trackingNo: 'JD7712000119',
    orderNo: 'ZG2026083000012',
    orderId: 'ord-demo-03',
    carrierCode: 'JD',
    carrierName: '京东',
    latestEvent: '派送异常：联系不上收件人',
    eventTime: '09-01 09:15',
    status: 'EXCEPTION',
    hasWarning: true,
    warningDetail: 'JD7712000119 已连续 2 次派送失败，已自动创建异常工单（见「异常订单」）。',
  },
]

export const PROTOTYPE_DEMO_QUEUE: import('@/api/admin-fulfillment').FulfillmentQueueItem[] = [
  {
    orderId: 'ord-demo-02',
    orderNo: 'ZG2026090100002',
    status: 'PAID',
    paidAt: '2026-09-01T16:05:00Z',
    createdAt: '2026-09-01T16:00:00Z',
    version: 0,
    totalAmount: '599.00',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓' },
    recipient: {
      receiver: '李同学',
      phone: '138****0001',
      provinceCode: '420000',
      cityCode: '420100',
      districtCode: '420111',
      detail: '湖北省武汉市洪山区珞瑜路 1037 号',
    },
    lines: [
      {
        orderItemId: 'item-02',
        skuId: 'sku-band3',
        skuCode: 'SKU-BAND-003',
        title: '昼夜心率手环 S3',
        specJson: '{"颜色":"曜石黑"}',
        orderedQuantity: 1,
        remainingQuantity: 1,
        imageUrl: 'https://picsum.photos/seed/band3/80/80',
      },
    ],
  },
  {
    orderId: 'ord-demo-03',
    orderNo: 'ZG2026090100003',
    status: 'PAID',
    paidAt: '2026-09-01T15:47:00Z',
    createdAt: '2026-09-01T15:40:00Z',
    version: 0,
    totalAmount: '918.00',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓' },
    recipient: {
      receiver: '王女士',
      phone: '139****0002',
      provinceCode: '420000',
      cityCode: '420200',
      districtCode: '420202',
      detail: '湖北省黄石市黄石港区湖滨大道 88 号',
    },
    lines: [
      {
        orderItemId: 'item-03',
        skuId: 'sku-kb1',
        skuCode: 'SKU-KB-001',
        title: '云文档机械键盘',
        specJson: '{"轴体":"红轴"}',
        orderedQuantity: 2,
        remainingQuantity: 2,
        imageUrl: 'https://picsum.photos/seed/keyboard1/80/80',
      },
    ],
  },
  {
    orderId: 'ord-demo-05',
    orderNo: 'ZG2026090100005',
    status: 'PICKING',
    paidAt: '2026-09-01T14:30:00Z',
    createdAt: '2026-09-01T14:20:00Z',
    version: 0,
    totalAmount: '249.00',
    warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓' },
    recipient: {
      receiver: '陈先生',
      phone: '137****0003',
      provinceCode: '420000',
      cityCode: '420700',
      districtCode: '420704',
      detail: '湖北省鄂州市鄂城区滨湖西路 12 号',
    },
    lines: [
      {
        orderItemId: 'item-05',
        skuId: 'sku-stand7',
        skuCode: 'SKU-ST-007',
        title: '显示器支架臂',
        specJson: '{"颜色":"太空灰"}',
        orderedQuantity: 1,
        remainingQuantity: 1,
        imageUrl: 'https://picsum.photos/seed/stand7/80/80',
      },
    ],
  },
]
