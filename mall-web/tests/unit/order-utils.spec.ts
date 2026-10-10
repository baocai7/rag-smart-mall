import { describe, expect, it } from 'vitest'
import type { Order } from '@/types/commerce'
import {
  afterSaleTicket,
  afterSaleTypeLabel,
  orderHeadExtra,
  orderStateHint,
  progressSteps,
  shippedAt,
} from '@/utils/order'

function stubOrder(overrides: Partial<Order> = {}): Order {
  return {
    id: 'o1',
    orderNo: 'ZG2026090100001',
    userId: 'u1',
    status: 'AFTER_SALE',
    goodsAmount: '100.00',
    freightAmount: '0.00',
    payAmount: '100.00',
    createdAt: '2026-09-01T10:00:00.000Z',
    updatedAt: '2026-09-01T12:00:00.000Z',
    items: [],
    timeline: [
      {
        status: 'AFTER_SALE',
        label: '售后申请 AS20260901-1024（退货退款 · 质量问题）',
        at: '2026-09-01T12:00:00.000Z',
        actor: 'user',
      },
    ],
    ...overrides,
  }
}

describe('afterSaleTicket', () => {
  it('parses service ticket from timeline', () => {
    expect(afterSaleTicket(stubOrder())).toBe('AS20260901-1024')
    expect(afterSaleTicket(stubOrder({ timeline: [] }))).toBe('')
  })
})

describe('afterSaleTypeLabel', () => {
  it('parses type from timeline label', () => {
    expect(afterSaleTypeLabel(stubOrder())).toBe('退货退款')
  })
})

describe('orderHeadExtra', () => {
  it('shows 服务单 for after-sale orders', () => {
    expect(orderHeadExtra(stubOrder())).toBe('服务单 AS20260901-1024')
  })
})

describe('orderStateHint', () => {
  it('keeps pending-pay countdown only in head tag', () => {
    expect(
      orderStateHint(
        stubOrder({
          status: 'PENDING_PAYMENT',
          timeline: [],
          createdAt: new Date().toISOString(),
        }),
      ),
    ).toBe('超时后自动关闭')
  })
})

describe('shippedAt / progressSteps', () => {
  it('falls back to latest shipment event when timeline lacks SHIPPED', () => {
    const order = stubOrder({
      status: 'SHIPPED',
      timeline: [{ status: 'PAID', label: '已支付', at: '2026-10-01T10:05:00Z' }],
      shipment: {
        company: '顺丰速运',
        trackingNo: 'SF1',
        events: [{ status: 'TRANSIT', label: '转运中', at: '2026-10-01T18:40:00Z' }],
      },
    })
    expect(shippedAt(order)).toBe('2026-10-01T18:40:00Z')
    const steps = progressSteps(order)
    expect(steps[2]?.state).toBe('done')
    expect(steps[3]?.state).toBe('current')
    expect(steps[3]?.time).not.toBe('配送中')
  })
})
