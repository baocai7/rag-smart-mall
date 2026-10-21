import { describe, expect, it } from 'vitest'
import {
  PROTOTYPE_DEMO_SHIPMENT,
  PROTOTYPE_WAYBILL_EVENTS,
  type WaybillEventItem,
} from '@/views/fulfillment/shipping-data'

describe('B10 Fulfillment Shipping Contract & Prototype Fidelity', () => {
  it('PROTOTYPE_DEMO_SHIPMENT matches mall-ui-prototype/admin/shipping.html baseline', () => {
    expect(PROTOTYPE_DEMO_SHIPMENT.shipmentId).toBe('ship-demo-05')
    expect(PROTOTYPE_DEMO_SHIPMENT.orderNo).toBe('ZG2026090100005')
    expect(PROTOTYPE_DEMO_SHIPMENT.status).toBe('PICKING')
    expect(PROTOTYPE_DEMO_SHIPMENT.shipmentVersion).toBe(0)
  })

  it('PROTOTYPE_WAYBILL_EVENTS correctly mirrors prototype table rows and alert', () => {
    expect(PROTOTYPE_WAYBILL_EVENTS).toHaveLength(3)

    const [sf, zto, jd] = PROTOTYPE_WAYBILL_EVENTS

    // Row 1: 顺丰速运
    expect(sf.trackingNo).toBe('SF1024888666')
    expect(sf.orderNo).toBe('ZG2026090100001')
    expect(sf.carrierName).toBe('顺丰')
    expect(sf.latestEvent).toContain('到达武汉转运中心')
    expect(sf.eventTime).toBe('18:40')
    expect(sf.status).toBe('TRANSIT')

    // Row 2: 中通快递
    expect(zto.trackingNo).toBe('ZT8823110002')
    expect(zto.orderNo).toBe('ZG2026083100018')
    expect(zto.carrierName).toBe('中通')
    expect(zto.latestEvent).toBe('已签收')
    expect(zto.eventTime).toBe('09-01 12:20')
    expect(zto.status).toBe('DELIVERED')

    // Row 3: 京东异常订单预警
    expect(jd.trackingNo).toBe('JD7712000119')
    expect(jd.orderNo).toBe('ZG2026083000012')
    expect(jd.carrierName).toBe('京东')
    expect(jd.latestEvent).toContain('派送异常')
    expect(jd.status).toBe('EXCEPTION')
    expect(jd.hasWarning).toBe(true)
    expect(jd.warningDetail).toContain('连续 2 次派送失败')
  })

  it('simulates shipment creation prepending newly dispatched waybill', () => {
    const list: WaybillEventItem[] = JSON.parse(JSON.stringify(PROTOTYPE_WAYBILL_EVENTS))
    const initialLength = list.length

    const newWaybill: WaybillEventItem = {
      trackingNo: 'SF8899001122',
      orderNo: PROTOTYPE_DEMO_SHIPMENT.orderNo,
      orderId: PROTOTYPE_DEMO_SHIPMENT.orderId,
      carrierCode: 'SF',
      carrierName: '顺丰',
      latestEvent: '包裹已出库，已通知快递揽收',
      eventTime: '刚刚',
      status: 'TRANSIT',
    }

    list.unshift(newWaybill)

    expect(list).toHaveLength(initialLength + 1)
    expect(list[0].trackingNo).toBe('SF8899001122')
    expect(list[0].status).toBe('TRANSIT')
    expect(list[0].orderNo).toBe('ZG2026090100005')
  })

  it('simulates appending tracking events updating existing waybill status', () => {
    const list: WaybillEventItem[] = JSON.parse(JSON.stringify(PROTOTYPE_WAYBILL_EVENTS))
    const sfItem = list.find((w) => w.trackingNo === 'SF1024888666')
    expect(sfItem?.status).toBe('TRANSIT')

    // Append delivered event
    if (sfItem) {
      sfItem.latestEvent = '客户已完成签收，感谢使用顺丰速运'
      sfItem.eventTime = '刚刚'
      sfItem.status = 'DELIVERED'
    }

    const updated = list.find((w) => w.trackingNo === 'SF1024888666')
    expect(updated?.status).toBe('DELIVERED')
    expect(updated?.latestEvent).toContain('客户已完成签收')
  })
})
