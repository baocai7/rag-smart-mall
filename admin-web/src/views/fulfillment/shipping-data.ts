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
