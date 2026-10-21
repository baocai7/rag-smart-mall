import { describe, expect, it } from 'vitest'
import { AFTER_SALE_TYPES, type Order } from '@/types/commerce'
import { dbApplyAfterSale } from '@/mocks/commerce-db'
import { afterSaleTicket } from '@/utils/order'

function createMockPaidOrder(overrides: Partial<Order> = {}): Order {
  return {
    id: 'ord-test-01',
    orderNo: 'ZG2026102200001',
    userId: 'u-current',
    status: 'PAID',
    goodsAmount: '299.00',
    freightAmount: '0.00',
    payAmount: '299.00',
    createdAt: '2026-10-22T10:00:00.000Z',
    updatedAt: '2026-10-22T10:05:00.000Z',
    addressSnapshot: {
      receiver: '张三',
      phone: '13800000000',
      province: '北京市',
      city: '北京市',
      district: '海淀区',
      detail: '中关村南大街 1 号',
    },
    items: [
      {
        productId: 'p1',
        skuId: 'sku-p1-01',
        title: '智听 Pro 降噪耳机',
        cover: 'https://example.com/p1.png',
        specsText: '曜石黑 · 旗舰版',
        unitPrice: '299.00',
        quantity: 1,
        amount: '299.00',
      },
    ],
    timeline: [
      { status: 'PENDING_PAYMENT', label: '订单已创建，待支付', at: '2026-10-22T10:00:00.000Z', actor: 'system' },
      { status: 'PAID', label: '买家已付款 ¥299.00', at: '2026-10-22T10:05:00.000Z', actor: 'user' },
    ],
    ...overrides,
  }
}

describe('C10 售后类型与输入校验契约', () => {
  it('只开放与当前数据库约束一致的两种售后类型（隐藏换货）', () => {
    expect(AFTER_SALE_TYPES).toEqual(['RETURN_REFUND', 'REFUND_ONLY'])
    expect(AFTER_SALE_TYPES).not.toContain('EXCHANGE')
  })

  it('申请售后时拦截空商品、空原因或少于 10 字的问题描述', async () => {
    const mockOrder = createMockPaidOrder({ id: 'ord-test-01' })
    localStorage.setItem('zg_orders_v1', JSON.stringify([mockOrder]))

    // 拦截空 SKU
    await expect(
      dbApplyAfterSale('u-current', 'ord-test-01', {
        type: 'RETURN_REFUND',
        reason: '质量问题',
        description: '耳机左耳完全没有声音，无法充电',
        skuIds: [],
      }),
    ).rejects.toThrow('请选择售后商品')

    // 拦截空原因
    await expect(
      dbApplyAfterSale('u-current', 'ord-test-01', {
        type: 'RETURN_REFUND',
        reason: '',
        description: '耳机左耳完全没有声音，无法充电',
        skuIds: ['sku-p1-01'],
      }),
    ).rejects.toThrow('请选择申请原因')

    // 拦截过短描述
    await expect(
      dbApplyAfterSale('u-current', 'ord-test-01', {
        type: 'RETURN_REFUND',
        reason: '质量问题',
        description: '太差了',
        skuIds: ['sku-p1-01'],
      }),
    ).rejects.toThrow('问题描述至少 10 个字')
  })

  it('订单在待付款或已取消等未支付状态下不可申请售后', async () => {
    const unpaidOrder = createMockPaidOrder({ id: 'ord-unpaid', status: 'PENDING_PAYMENT' })
    localStorage.setItem('zg_orders_v1', JSON.stringify([unpaidOrder]))

    await expect(
      dbApplyAfterSale('u-current', 'ord-unpaid', {
        type: 'REFUND_ONLY',
        reason: '未发货想退款',
        description: '不想要了，请退款给我原路退回',
        skuIds: ['sku-p1-01'],
      }),
    ).rejects.toThrow('当前状态不可申请售后')
  })

  it('售后申请成功后，生成 AS 开头服务单号，流转为 AFTER_SALE 并写入订单时间线', async () => {
    // 准备 mock 订单环境
    const mockOrder = createMockPaidOrder({ id: 'ord-test-apply-01' })
    localStorage.setItem('zg_orders_v1', JSON.stringify([mockOrder]))

    const result = await dbApplyAfterSale('u-current', 'ord-test-apply-01', {
      type: 'RETURN_REFUND',
      reason: '质量问题',
      description: '收到货后发现充电盒接口松动，充不上电',
      skuIds: ['sku-p1-01'],
    })

    expect(result.ticketNo).toMatch(/^AS\d{8}-\d{4}$/)
    expect(result.order.status).toBe('AFTER_SALE')

    const lastTimeline = result.order.timeline[result.order.timeline.length - 1]
    expect(lastTimeline.status).toBe('AFTER_SALE')
    expect(lastTimeline.label).toContain(result.ticketNo)
    expect(lastTimeline.label).toContain('退货退款')
    expect(lastTimeline.label).toContain('质量问题')

    // 验证 helper 正常解析出服务单号
    const extracted = afterSaleTicket(result.order)
    expect(extracted).toBe(result.ticketNo)
  })

  it('C09 订单详情页根据售后单号生成精准 AI 客服深链', () => {
    const afterSaleOrder = createMockPaidOrder({
      status: 'AFTER_SALE',
      timeline: [
        {
          status: 'AFTER_SALE',
          label: '售后申请 AS20261022-8888（退货退款 · 质量问题）',
          at: '2026-10-22T11:00:00Z',
          actor: 'user',
        },
      ],
    })

    const ticket = afterSaleTicket(afterSaleOrder)
    expect(ticket).toBe('AS20261022-8888')

    const ctaTo = `/assistant?q=${encodeURIComponent(`我的售后单 ${ticket} 进度如何`)}`
    expect(ctaTo).toBe('/assistant?q=%E6%88%91%E7%9A%84%E5%94%AE%E5%90%8E%E5%8D%95%20AS20261022-8888%20%E8%BF%9B%E5%BA%A6%E5%A6%82%E4%BD%95')
  })
})
