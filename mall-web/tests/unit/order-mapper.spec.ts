import { describe, expect, it } from 'vitest'
import {
  mapOrderDetailDto,
  mapOrderSummaryDto,
  normalizeOrderList,
} from '@/api/domains/order/order.mapper'

describe('order mapper', () => {
  it('maps Day25 list summaries without address or timeline', () => {
    const order = mapOrderSummaryDto({
      id: '1',
      orderNo: 'O1',
      status: 'PENDING_PAYMENT',
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T10:00:00Z',
      goodsAmount: '99.90',
      freightAmount: '0.00',
      payAmount: '99.90',
      items: [
        {
          productId: '10',
          skuId: '11',
          title: 'Demo',
          cover: '/c',
          specsText: 'Black',
          unitPrice: '99.90',
          quantity: 1,
          amount: '99.90',
        },
      ],
    })
    expect(order.orderNo).toBe('O1')
    expect(order.addressSnapshot.receiver).toBe('')
    expect(order.timeline).toEqual([])
    expect(order.items[0]?.skuId).toBe('11')
  })

  it('maps Day25 detail with shipment timeline and paidAt from PAID event', () => {
    const order = mapOrderDetailDto({
      id: '1',
      orderNo: 'O1',
      userId: '9',
      status: 'PAID',
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T10:05:00Z',
      remark: '',
      goodsAmount: '99.90',
      freightAmount: '0.00',
      payAmount: '99.90',
      addressSnapshot: {
        receiver: '张三',
        phone: '13800000000',
        province: '广东省',
        city: '深圳市',
        district: '南山区',
        detail: '科技园',
      },
      items: [],
      timeline: [
        { status: 'PENDING_PAYMENT', label: '待支付', at: '2026-10-01T10:00:00Z', actor: 'USER' },
        { status: 'PAID', label: '已支付', at: '2026-10-01T10:05:00Z', actor: 'PAYMENT' },
      ],
      shipment: null,
      idempotencyKey: 'idem-1',
    })
    expect(order.paidAt).toBe('2026-10-01T10:05:00Z')
    expect(order.shipment).toBeUndefined()
    expect(order.addressSnapshot.city).toBe('深圳市')
  })

  it('maps Day30B shipment events and drops empty shipment shells', () => {
    const withShipment = mapOrderDetailDto({
      id: '1',
      orderNo: 'O1',
      userId: '9',
      status: 'SHIPPED',
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T12:00:00Z',
      remark: '',
      goodsAmount: '99.90',
      freightAmount: '0.00',
      payAmount: '99.90',
      addressSnapshot: {
        receiver: '张三',
        phone: '13800000000',
        province: '湖北省',
        city: '武汉市',
        district: '洪山区',
        detail: '光谷',
      },
      items: [],
      timeline: [
        { status: 'PAID', label: '已支付', at: '2026-10-01T10:05:00Z', actor: 'PAYMENT' },
        { status: 'SHIPPED', label: '已发货', at: '2026-10-01T11:00:00Z', actor: 'FULFILLMENT' },
      ],
      shipment: {
        company: '顺丰速运',
        trackingNo: 'SF1024888666',
        events: [
          {
            status: 'TRANSIT',
            label: '到达武汉转运中心',
            at: '2026-10-01T18:40:00Z',
            actor: 'MOCK_LOGISTICS',
          },
          {
            status: 'SHIPPED',
            label: '已发货',
            at: '2026-10-01T11:00:00Z',
            actor: 'FULFILLMENT',
          },
        ],
      },
      idempotencyKey: 'idem-1',
      paidAt: '2026-10-01T10:05:00Z',
    })
    expect(withShipment.shipment?.company).toBe('顺丰速运')
    expect(withShipment.shipment?.trackingNo).toBe('SF1024888666')
    expect(withShipment.shipment?.events).toHaveLength(2)
    expect(withShipment.shipment?.events[0]?.label).toBe('到达武汉转运中心')

    const dropped = mapOrderDetailDto({
      id: '2',
      orderNo: 'O2',
      userId: '9',
      status: 'PAID',
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T10:00:00Z',
      remark: '',
      goodsAmount: '1.00',
      freightAmount: '0.00',
      payAmount: '1.00',
      addressSnapshot: withShipment.addressSnapshot,
      items: [],
      timeline: [],
      shipment: { company: '  ', trackingNo: '', events: [] },
      idempotencyKey: 'idem-2',
    })
    expect(dropped.shipment).toBeUndefined()
  })

  it('normalizes mock arrays and backend page envelopes', () => {
    const fromMock = normalizeOrderList([
      {
        id: '1',
        orderNo: 'O1',
        userId: 'u',
        status: 'PAID',
        createdAt: 't',
        updatedAt: 't',
        remark: '',
        goodsAmount: '1',
        freightAmount: '0',
        payAmount: '1',
        addressSnapshot: {
          receiver: 'a',
          phone: 'b',
          province: 'c',
          city: 'd',
          district: 'e',
          detail: 'f',
        },
        items: [],
        timeline: [],
        idempotencyKey: 'k',
      },
    ])
    expect(fromMock).toHaveLength(1)

    const fromPage = normalizeOrderList({
      items: [
        {
          id: '2',
          orderNo: 'O2',
          status: 'SHIPPED',
          createdAt: 't',
          updatedAt: 't',
          goodsAmount: '1',
          freightAmount: '0',
          payAmount: '1',
          items: [],
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    })
    expect(fromPage[0]?.status).toBe('SHIPPED')
  })
})
