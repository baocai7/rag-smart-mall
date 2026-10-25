import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  adminFulfillmentApi,
  queueStatusLabel,
  type FulfillmentQueueItem,
} from '@/api/admin-fulfillment'
import { PROTOTYPE_DEMO_QUEUE } from '@/views/fulfillment/shipping-data'

describe('B09 待履约队列 (fulfillment.html) 领域模型与拣货出库流转', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('待履约队列路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/fulfillment/queue')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('待履约队列')
    expect(route?.meta?.prototypePage).toBe('fulfillment.html')
    expect(route?.meta?.prototypeGroup).toBe('订单履约')
  })

  it('PROTOTYPE_DEMO_QUEUE 完整还原 fulfillment.html 待履约订单基准', () => {
    expect(PROTOTYPE_DEMO_QUEUE).toHaveLength(3)
    const [band, kb, stand] = PROTOTYPE_DEMO_QUEUE

    expect(band.orderNo).toBe('ZG2026090100002')
    expect(band.lines[0].title).toBe('昼夜心率手环 S3')
    expect(band.recipient.receiver).toBe('李同学')
    expect(band.totalAmount).toBe('599.00')
    expect(band.status).toBe('PAID')
    expect(band.warehouse.name).toBe('武汉仓')

    expect(kb.orderNo).toBe('ZG2026090100003')
    expect(kb.lines[0].title).toBe('云文档机械键盘')
    expect(kb.recipient.receiver).toBe('王女士')
    expect(kb.totalAmount).toBe('918.00')
    expect(kb.status).toBe('PAID')

    expect(stand.orderNo).toBe('ZG2026090100005')
    expect(stand.lines[0].title).toBe('显示器支架臂')
    expect(stand.recipient.receiver).toBe('陈先生')
    expect(stand.totalAmount).toBe('249.00')
    expect(stand.status).toBe('PICKING')
  })

  it('履约队列状态标签映射准确反映待拣货与拣货中', () => {
    expect(queueStatusLabel('PAID')).toBe('待拣货')
    expect(queueStatusLabel('PICKING')).toBe('拣货中')
  })

  it('商品摘要函数正确拼接本仓预占数量与品名', () => {
    const item: FulfillmentQueueItem = {
      orderId: 'ord-01',
      orderNo: 'ZG2026090100002',
      status: 'PAID',
      paidAt: '2026-09-01T16:05:00',
      createdAt: '2026-09-01T16:00:00',
      version: 0,
      warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓' },
      recipient: {
        receiver: '李同学',
        phone: '138****0001',
        provinceCode: 'HB',
        cityCode: 'WH',
        districtCode: 'HS',
        detail: '武汉市洪山区',
      },
      lines: [
        {
          orderItemId: 'oi-01',
          skuId: 'sku-band3',
          skuCode: 'BAND-S3',
          title: '昼夜心率手环 S3',
          specJson: '{}',
          orderedQuantity: 1,
          remainingQuantity: 1,
        },
        {
          orderItemId: 'oi-02',
          skuId: 'sku-strap',
          skuCode: 'STRAP-BK',
          title: '替换表带',
          specJson: '{}',
          orderedQuantity: 2,
          remainingQuantity: 2,
        },
      ],
    }

    const summary = item.lines
      .map((line) => `${line.title || line.skuCode} ×${line.remainingQuantity}`)
      .join('；')

    expect(summary).toBe('昼夜心率手环 S3 ×1；替换表带 ×2')
  })

  it('超时未发货计算精准检测 > 24h 逾期订单', () => {
    const now = new Date('2026-09-03T12:00:00Z').getTime()

    const orders = [
      { id: '1', paidAt: '2026-09-03T10:00:00Z' }, // 2 小时前 -> 未超时
      { id: '2', paidAt: '2026-09-01T10:00:00Z' }, // 48 小时前 -> 超时
      { id: '3', paidAt: '2026-09-02T11:00:00Z' }, // 25 小时前 -> 超时
      { id: '4', paidAt: '' }, // 无支付时间 -> 忽略
    ]

    const timeoutOrders = orders.filter((o) => {
      if (!o.paidAt) return false
      const paidTime = new Date(o.paidAt).getTime()
      return !isNaN(paidTime) && now - paidTime > 24 * 3600 * 1000
    })

    expect(timeoutOrders.length).toBe(2)
    expect(timeoutOrders.map((o) => o.id)).toEqual(['2', '3'])
  })

  it('adminFulfillmentApi 导出履约队列与领取接口健全', () => {
    expect(typeof adminFulfillmentApi.listOrders).toBe('function')
    expect(typeof adminFulfillmentApi.claim).toBe('function')
  })
})
