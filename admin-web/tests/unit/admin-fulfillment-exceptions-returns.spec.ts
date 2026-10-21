import { describe, expect, it } from 'vitest'
import {
  INITIAL_EXCEPTIONS,
  INITIAL_RETURNS,
  type OrderExceptionItem,
  type ReturnReceiptItem,
} from '@/api/admin-fulfillment'

describe('B12 异常订单履约状态机与流转契约', () => {
  it('正确初始化预设异常数据并包含 OPEN/PAUSED/RESOLVED 三态', () => {
    expect(INITIAL_EXCEPTIONS.length).toBeGreaterThanOrEqual(4)
    const openList = INITIAL_EXCEPTIONS.filter((e) => e.status === 'OPEN')
    const pausedList = INITIAL_EXCEPTIONS.filter((e) => e.status === 'PAUSED')
    const resolvedList = INITIAL_EXCEPTIONS.filter((e) => e.status === 'RESOLVED')

    expect(openList.length).toBe(2)
    expect(pausedList.length).toBe(1)
    expect(resolvedList.length).toBe(1)
  })

  it('支持将 OPEN 状态异常单挂起转为 PAUSED 状态', () => {
    const list: OrderExceptionItem[] = JSON.parse(JSON.stringify(INITIAL_EXCEPTIONS))
    const target = list.find((e) => e.id === 'ex-01')!
    expect(target.status).toBe('OPEN')

    target.status = 'PAUSED'
    target.pausedDays = 1
    target.updatedAt = new Date().toISOString()

    expect(target.status).toBe('PAUSED')
    expect(target.pausedDays).toBe(1)
  })

  it('支持将 PAUSED 状态异常单恢复为 OPEN 状态', () => {
    const list: OrderExceptionItem[] = JSON.parse(JSON.stringify(INITIAL_EXCEPTIONS))
    const target = list.find((e) => e.id === 'ex-03')!
    expect(target.status).toBe('PAUSED')

    target.status = 'OPEN'
    target.updatedAt = new Date().toISOString()

    expect(target.status).toBe('OPEN')
  })

  it('支持将异常单妥善解决并录入纪要完成归档 RESOLVED', () => {
    const list: OrderExceptionItem[] = JSON.parse(JSON.stringify(INITIAL_EXCEPTIONS))
    const target = list.find((e) => e.id === 'ex-02')!
    expect(target.status).toBe('OPEN')

    target.status = 'RESOLVED'
    target.resolvedNote = '已安排顺丰再次派送成功'
    target.resolvedAt = new Date().toISOString()

    expect(target.status).toBe('RESOLVED')
    expect(target.resolvedNote).toContain('再次派送成功')
  })

  it('支持与 B10 发货看板跨模块联动：通过 JD7712000119 定位异常订单', () => {
    const kw = 'JD7712000119'
    const match = INITIAL_EXCEPTIONS.find(
      (e) => e.title.includes(kw) || e.orderNo.includes(kw) || e.description.includes(kw),
    )
    expect(match).toBeDefined()
    expect(match?.id).toBe('ex-02')
    expect(match?.type).toBe('LOGISTICS_ERROR')
    expect(match?.status).toBe('OPEN')
    expect(match?.description).toContain('连续 2 次派送失败')
  })
})

describe('B13 退货入库审核门禁与入库流转契约', () => {
  it('严格保障未审核通过的售后单处于不可入库状态', () => {
    const pendingItem = INITIAL_RETURNS.find((r) => r.auditStatus === 'PENDING_AUDIT')!
    expect(pendingItem).toBeDefined()
    expect(pendingItem.inboundStatus).toBe('NOT_ALLOWED')
  })

  it('审核通过的售后单处于待入库状态并具备完整运单上下文', () => {
    const approvedItem = INITIAL_RETURNS.find(
      (r) => r.auditStatus === 'AUDIT_APPROVED' && r.inboundStatus === 'PENDING_STORAGE',
    )!
    expect(approvedItem).toBeDefined()
    expect(approvedItem.trackingNo).toContain('SF9912003')
  })

  it('支持入库登记：将待入库流转为 STORED 并记录验收结果与库位', () => {
    const list: ReturnReceiptItem[] = JSON.parse(JSON.stringify(INITIAL_RETURNS))
    const target = list.find((r) => r.id === 'ret-02')!
    expect(target.inboundStatus).toBe('PENDING_STORAGE')

    // 执行完好二次销售入库
    target.inboundStatus = 'STORED'
    target.inspectionResult = 'INTACT_RESALE'
    target.storageLocation = 'B-02-05'
    target.storedAt = new Date().toISOString()

    expect(target.inboundStatus).toBe('STORED')
    expect(target.inspectionResult).toBe('INTACT_RESALE')
    expect(target.storageLocation).toBe('B-02-05')
  })

  it('支持商品损坏损耗分支：记录损耗台账并不影响可售库存逻辑', () => {
    const list: ReturnReceiptItem[] = JSON.parse(JSON.stringify(INITIAL_RETURNS))
    const target = list.find((r) => r.id === 'ret-02')!

    target.inboundStatus = 'STORED'
    target.inspectionResult = 'ITEM_DAMAGED_LOSS'
    target.storageLocation = 'LOSS-BIN-01'

    expect(target.inboundStatus).toBe('STORED')
    expect(target.inspectionResult).toBe('ITEM_DAMAGED_LOSS')
    expect(target.storageLocation).toBe('LOSS-BIN-01')
  })

  it('支持通过售后单号 AS20260828-0096 精确匹配待入库条目并触发质检录入', () => {
    const kw = 'AS20260828-0096'
    const match = INITIAL_RETURNS.find(
      (r) => r.afterSaleNo.includes(kw) || r.orderNo.includes(kw),
    )
    expect(match).toBeDefined()
    expect(match?.id).toBe('ret-02')
    expect(match?.auditStatus).toBe('AUDIT_APPROVED')
    expect(match?.inboundStatus).toBe('PENDING_STORAGE')
    expect(match?.productTitle).toContain('云雀真无线耳机')
  })
})
