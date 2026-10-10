import { describe, expect, it } from 'vitest'
import {
  buildOrderLogisticsFact,
  extractOrderNoHint,
  isOrderLogisticsQuestion,
} from '@/api/domains/order/order-logistics-fact'
import type { Order } from '@/types/commerce'

function stubOrder(overrides: Partial<Order> = {}): Order {
  return {
    id: '1',
    orderNo: 'ZG202610080001',
    userId: '9',
    status: 'SHIPPED',
    createdAt: '2026-10-08T10:00:00Z',
    updatedAt: '2026-10-08T12:00:00Z',
    remark: '',
    goodsAmount: '99.00',
    freightAmount: '0.00',
    payAmount: '99.00',
    addressSnapshot: {
      receiver: '张三',
      phone: '13800000000',
      province: '湖北省',
      city: '武汉市',
      district: '洪山区',
      detail: '光谷',
    },
    items: [],
    timeline: [],
    idempotencyKey: 'k',
    shipment: {
      company: '顺丰速运',
      trackingNo: 'SF1024888666',
      events: [
        { status: 'TRANSIT', label: '到达武汉转运中心', at: '2026-10-08T18:40:00Z' },
      ],
    },
    ...overrides,
  }
}

describe('isOrderLogisticsQuestion', () => {
  it('detects logistics intent and skips pure after-sale tickets', () => {
    expect(isOrderLogisticsQuestion('订单 ZG202610080001 物流')).toBe(true)
    expect(isOrderLogisticsQuestion('我的包裹到哪里了？')).toBe(true)
    expect(isOrderLogisticsQuestion('售后单 AS20260901-1024 进度如何')).toBe(false)
  })
})

describe('extractOrderNoHint', () => {
  it('reads labeled or ZG order numbers', () => {
    expect(extractOrderNoHint('订单 ZG202610080001 物流')).toBe('ZG202610080001')
    expect(extractOrderNoHint('查一下 ZG202610080099')).toBe('ZG202610080099')
    expect(extractOrderNoHint('我的包裹到哪里了')).toBe('')
  })
})

describe('buildOrderLogisticsFact', () => {
  it('labels source as order detail API not MCP', () => {
    const fact = buildOrderLogisticsFact(stubOrder())
    expect(fact.toolResult.source).toContain('订单详情 API')
    expect(fact.toolResult.toolName).toBe('get_order_detail')
    expect(fact.text).toContain('顺丰速运')
    expect(fact.text).toContain('非 MCP')
    expect(fact.toolResult.fields.some((f) => f.label === '轨迹')).toBe(true)
  })

  it('explains unpaid / unshipped without inventing tracking', () => {
    const pending = buildOrderLogisticsFact(
      stubOrder({ status: 'PENDING_PAYMENT', shipment: undefined }),
    )
    expect(pending.text).toContain('待支付')
    expect(pending.toolResult.fields.some((f) => f.label === '物流')).toBe(false)

    const paid = buildOrderLogisticsFact(stubOrder({ status: 'PAID', shipment: undefined }))
    expect(paid.text).toContain('尚未发货')
  })
})
