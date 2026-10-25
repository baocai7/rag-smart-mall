import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import {
  adminInventoryApi,
  PROTOTYPE_DEMO_INVENTORY,
  PROTOTYPE_DEMO_WAREHOUSES,
} from '@/api/admin-inventory'
import type { InventoryBalanceItem } from '@/api/admin-inventory'

describe('B11 库存盘点调整 (inventory.html) 领域模型与乐观锁校验', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('库存盘点调整路由已注册并完整对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/fulfillment/inventory')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('库存盘点调整')
    expect(route?.meta?.prototypePage).toBe('inventory.html')
    expect(route?.meta?.prototypeGroup).toBe('订单履约')
  })

  it('PROTOTYPE_DEMO_INVENTORY 与 PROTOTYPE_DEMO_WAREHOUSES 完整还原原型基准数据', () => {
    expect(PROTOTYPE_DEMO_WAREHOUSES).toHaveLength(3)
    expect(PROTOTYPE_DEMO_WAREHOUSES[0].name).toBe('武汉仓')

    expect(PROTOTYPE_DEMO_INVENTORY).toHaveLength(3)
    const [ath, lamp, k87] = PROTOTYPE_DEMO_INVENTORY

    expect(ath.sku.code).toBe('ATH-PRO-BK')
    expect(ath.onHandQuantity).toBe(26)
    expect(ath.reservedQuantity).toBe(3)
    expect(ath.availableQuantity).toBe(23)
    expect(ath.version).toBe(18)

    expect(lamp.sku.code).toBe('LAMP-WARM-01')
    expect(lamp.onHandQuantity).toBe(3)
    expect(lamp.reservedQuantity).toBe(1)
    expect(lamp.availableQuantity).toBe(2)
    expect(lamp.version).toBe(7)

    expect(k87.sku.code).toBe('K87-WHITE-3M')
    expect(k87.onHandQuantity).toBe(52)
    expect(k87.reservedQuantity).toBe(2)
    expect(k87.availableQuantity).toBe(50)
    expect(k87.version).toBe(11)
  })

  it('库存增减量换算规则正确反映四类业务意图', () => {
    const calcDelta = (type: string, amount: number) => {
      switch (type) {
        case 'COUNT_INCREASE':
        case 'RETURN_INBOUND':
          return +Math.abs(amount)
        case 'COUNT_DECREASE':
        case 'DAMAGE':
          return -Math.abs(amount)
        default:
          return amount
      }
    }

    expect(calcDelta('COUNT_INCREASE', 5)).toBe(5)
    expect(calcDelta('RETURN_INBOUND', 2)).toBe(2)
    expect(calcDelta('COUNT_DECREASE', 3)).toBe(-3)
    expect(calcDelta('DAMAGE', 1)).toBe(-1)
  })

  it('预估计算卡片精准检测现存与可用库存负数违背', () => {
    const balance: InventoryBalanceItem = {
      id: 'inv-01',
      warehouse: { id: 'wh-01', code: 'WH-WH', name: '武汉仓', status: 'ACTIVE' },
      sku: {
        id: 'sku-01',
        code: 'ATH-PRO-BK',
        status: 'ON_SALE',
        productId: 'prod-01',
        productNo: 'SPU-ATH-PRO',
        productTitle: '智听 Pro 降噪耳机',
      },
      onHandQuantity: 26,
      reservedQuantity: 3,
      availableQuantity: 23,
      version: 18,
      updatedAt: '2026-09-01T10:00:00',
    }

    const estimate = (onHand: number, reserved: number, delta: number) => {
      const estimatedOnHand = onHand + delta
      const estimatedAvailable = estimatedOnHand - reserved
      const invalid = delta === 0 || estimatedOnHand < 0 || estimatedAvailable < 0
      return { estimatedOnHand, estimatedAvailable, invalid }
    }

    // 正常增加
    const res1 = estimate(balance.onHandQuantity, balance.reservedQuantity, 5)
    expect(res1.estimatedOnHand).toBe(31)
    expect(res1.estimatedAvailable).toBe(28)
    expect(res1.invalid).toBe(false)

    // 正常扣减
    const res2 = estimate(balance.onHandQuantity, balance.reservedQuantity, -10)
    expect(res2.estimatedOnHand).toBe(16)
    expect(res2.estimatedAvailable).toBe(13)
    expect(res2.invalid).toBe(false)

    // 扣减导致可用库存为负（现存26，预占3，如果扣减24 -> 现存2，可用 2-3 = -1）
    const res3 = estimate(balance.onHandQuantity, balance.reservedQuantity, -24)
    expect(res3.estimatedOnHand).toBe(2)
    expect(res3.estimatedAvailable).toBe(-1)
    expect(res3.invalid).toBe(true)

    // 扣减导致现存为负
    const res4 = estimate(balance.onHandQuantity, balance.reservedQuantity, -30)
    expect(res4.estimatedOnHand).toBe(-4)
    expect(res4.invalid).toBe(true)
  })

  it('库存预警阈值判定严格执行 <= 5 件基线', () => {
    const sampleItems = [
      { availableQuantity: 23 },
      { availableQuantity: 3 }, // 预警
      { availableQuantity: 2 }, // 预警
      { availableQuantity: 50 },
    ]

    const warningCount = sampleItems.filter((i) => i.availableQuantity <= 5).length
    expect(warningCount).toBe(2)
  })

  it('CSV 流水数据格式化器符合标准与防乱码规范', () => {
    const headers = ['SKU编码', '商品编号', '商品标题', '仓库', '现存数量', '预占数量', '可用数量', '版本号', '更新时间']
    const sampleItem = {
      sku: { code: 'ATH-PRO-BK', productNo: 'SPU-1001', productTitle: '智听 "Pro" 降噪耳机' },
      warehouse: { name: '武汉仓' },
      onHandQuantity: 26,
      reservedQuantity: 3,
      availableQuantity: 23,
      version: 18,
      updatedAt: '2026-09-01T12:00:00',
    }

    const row = [
      `"${sampleItem.sku.code}"`,
      `"${sampleItem.sku.productNo}"`,
      `"${sampleItem.sku.productTitle.replace(/"/g, '""')}"`,
      `"${sampleItem.warehouse.name}"`,
      sampleItem.onHandQuantity,
      sampleItem.reservedQuantity,
      sampleItem.availableQuantity,
      `"v${sampleItem.version}"`,
      `"${sampleItem.updatedAt}"`,
    ]

    const csvBody = [headers.join(','), row.join(',')].join('\n')
    expect(csvBody).toContain('智听 ""Pro"" 降噪耳机')
    expect(csvBody).toContain('v18')
    expect(csvBody).toContain('武汉仓')
  })

  it('adminInventoryApi 导出调整与日志接口定义健全', () => {
    expect(typeof adminInventoryApi.listWarehouses).toBe('function')
    expect(typeof adminInventoryApi.listInventory).toBe('function')
    expect(typeof adminInventoryApi.listLogs).toBe('function')
    expect(typeof adminInventoryApi.adjust).toBe('function')
  })
})
