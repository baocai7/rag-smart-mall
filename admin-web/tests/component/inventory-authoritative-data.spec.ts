import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'

const api = vi.hoisted(() => ({ listWarehouses: vi.fn(), listInventory: vi.fn(), listLogs: vi.fn(), adjust: vi.fn() }))
vi.mock('@/api/admin-inventory', async original => ({
  ...await original<typeof import('@/api/admin-inventory')>(), adminInventoryApi: api,
}))
vi.mock('@iconify/vue', () => ({ Icon: { render: () => null } }))
import Inventory from '@/views/fulfillment/Inventory.vue'

let app: App | undefined
let host: HTMLDivElement
const warehouse = { id: '101', code: 'TEST-WH', name: '合成测试仓库', regionCode: 'TEST', status: 'ACTIVE' }
const balance = {
  id: '201', warehouse,
  sku: { id: '301', code: 'SYNTHETIC-SKU', status: 'ON_SALE', productId: '401', productNo: 'SYNTHETIC-PRODUCT', productTitle: '合成测试商品' },
  onHandQuantity: 10, reservedQuantity: 3, availableQuantity: 7, version: 4, updatedAt: '2026-12-01T00:00:00Z',
}
const emptyInventory = () => ({ items: [], total: 0, page: 1, size: 20 })
const stockedInventory = () => ({ ...emptyInventory(), items: [balance], total: 37 })
const emptyLogs = () => ({ inventoryId: balance.id, items: [], total: 0, page: 1, size: 20 })
function button(text: string): HTMLButtonElement {
  const found = Array.from(document.querySelectorAll('button')).find(node => node.textContent?.trim() === text)
  expect(found, `button ${text}`).toBeDefined()
  return found!
}
async function open() {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { render: () => null } }] })
  await router.push('/'); await router.isReady()
  host = document.createElement('div'); document.body.append(host)
  app = createApp(Inventory).use(router).use(ElementPlus); app.mount(host)
  await vi.waitFor(() => expect(api.listInventory).toHaveBeenCalled())
  await nextTick()
}
async function loaded() { await vi.waitFor(() => expect(host.querySelector('.sku-code-tag')?.textContent).toBe('SYNTHETIC-SKU')) }
beforeEach(() => {
  vi.resetAllMocks()
  api.listWarehouses.mockResolvedValue([warehouse])
  api.listInventory.mockResolvedValue(emptyInventory())
  api.listLogs.mockResolvedValue(emptyLogs())
  vi.spyOn(ElMessage, 'success').mockImplementation(() => ({ close: vi.fn() }))
  vi.spyOn(ElMessage, 'error').mockImplementation(() => ({ close: vi.fn() }))
  vi.spyOn(ElMessage, 'warning').mockImplementation(() => ({ close: vi.fn() }))
  vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm' as Awaited<ReturnType<typeof ElMessageBox.confirm>>)
})
afterEach(() => { app?.unmount(); host?.remove(); ElMessage.closeAll(); vi.restoreAllMocks() })

describe('B11 authoritative inventory and ledger display', () => {
  it('keeps legitimate empty warehouse and inventory results empty, including totals', async () => {
    api.listWarehouses.mockResolvedValue([])
    await open()
    expect(host.querySelectorAll('.sku-code-tag')).toHaveLength(0)
    expect(host.querySelector('.stat-card .num')?.textContent).toBe('0')
    expect(host.querySelectorAll('.stat-card')[2]?.textContent).toContain('本页已确认调整0')
    expect(host.querySelector('.wh-badge')?.textContent).toContain('全部授权仓库')
    expect(host.textContent).not.toContain('武汉')
    expect(host.textContent).not.toContain('库存充裕安全')
    expect(host.textContent).toContain('当前筛选下没有库存余额数据')
    expect(button('导出平衡表').disabled).toBe(true)
    expect(api.adjust).not.toHaveBeenCalled()
  })

  it.each([
    { code: 'ERR-003', message: '当前账号无权限执行该操作' },
    { code: 'ERR-009', message: '依赖服务暂不可用，请稍后重试' },
  ])('shows $code as a retryable failure without inventing rows or a zero total', async ({ code, message }) => {
    api.listInventory.mockRejectedValueOnce({ code })
    await open()
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')?.textContent).toContain(message))
    expect(host.querySelectorAll('.sku-code-tag')).toHaveLength(0)
    expect(host.querySelector('.stat-card .num')?.textContent).toBe('—')
    expect(button('导出平衡表').disabled).toBe(true)
    button('重试库存查询').click()
    await vi.waitFor(() => expect(host.querySelector('.stat-card .num')?.textContent).toBe('0'))
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(api.listInventory).toHaveBeenCalledTimes(2)
    expect(api.adjust).not.toHaveBeenCalled()
  })

  it('reports warehouse failure independently and only offers actual recovered warehouses', async () => {
    api.listWarehouses.mockRejectedValueOnce(new Error('合成仓库读取失败'))
    api.listInventory.mockResolvedValue(stockedInventory())
    await open(); await loaded()
    expect(host.querySelector('[role="alert"]')?.textContent).toContain('合成仓库读取失败')
    expect(host.querySelector('.stat-card .num')?.textContent).toBe('37')
    expect((host.querySelector('.el-select input') as HTMLInputElement).disabled).toBe(true)
    button('重试仓库查询').click()
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')).toBeNull())
    expect(api.listWarehouses).toHaveBeenCalledTimes(2)
    expect((host.querySelector('.el-select input') as HTMLInputElement).disabled).toBe(false)
  })

  it('treats an invalid inventory response as an error and clears previously loaded rows', async () => {
    api.listInventory.mockResolvedValueOnce(stockedInventory()).mockResolvedValueOnce({ items: null, total: 37 })
    await open(); await loaded()
    button('刷新').click()
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')?.textContent).toContain('库存列表响应格式异常'))
    expect(host.querySelectorAll('.sku-code-tag')).toHaveLength(0)
    expect(host.querySelector('.stat-card .num')?.textContent).toBe('—')
    expect(button('导出平衡表').disabled).toBe(true)
  })

  it('renders an empty ledger as empty without a fabricated adjustment', async () => {
    api.listInventory.mockResolvedValue(stockedInventory())
    await open(); await loaded(); button('流水').click()
    await vi.waitFor(() => expect(document.querySelector('.drawer-inner')?.textContent).toContain('该商品暂无变动流水'))
    expect(api.listLogs).toHaveBeenCalledWith('201', 1, 20)
    expect(document.querySelector('.drawer-inner')?.textContent).not.toContain('月度盘点差异（盘盈）')
    expect(document.querySelector('.drawer-inner .total-text')?.textContent).toContain('0')
  })

  it('keeps a failed ledger distinct from empty and retries only its read', async () => {
    api.listInventory.mockResolvedValue(stockedInventory())
    api.listLogs.mockRejectedValueOnce({ code: 'ERR-003' })
    await open(); await loaded(); button('流水').click()
    await vi.waitFor(() => expect(document.querySelector('.drawer-inner [role="alert"]')?.textContent).toContain('当前账号无权限执行该操作'))
    expect(document.querySelector('.drawer-inner')?.textContent).not.toContain('该商品暂无变动流水')
    button('重试流水查询').click()
    await vi.waitFor(() => expect(document.querySelector('.drawer-inner')?.textContent).toContain('该商品暂无变动流水'))
    expect(document.querySelector('.drawer-inner [role="alert"]')).toBeNull()
    expect(api.listLogs).toHaveBeenCalledTimes(2)
    expect(api.adjust).not.toHaveBeenCalled()
  })

  it('ignores a late successful query after the newer query failed', async () => {
    let resolveOld!: (value: ReturnType<typeof stockedInventory>) => void
    api.listInventory.mockImplementationOnce(() => new Promise(resolve => { resolveOld = resolve }))
      .mockRejectedValueOnce(new Error('合成新查询失败'))
    await open()
    const input = host.querySelector('input[placeholder="搜索 SKU 编码 / 商品编号 / 标题…"]') as HTMLInputElement
    input.value = 'new'; input.dispatchEvent(new Event('input', { bubbles: true }))
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter', bubbles: true }))
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')?.textContent).toContain('合成新查询失败'))
    resolveOld(stockedInventory()); await nextTick(); await nextTick()
    expect(host.querySelectorAll('.sku-code-tag')).toHaveLength(0)
    expect(host.querySelector('.stat-card .num')?.textContent).toBe('—')
    expect(host.querySelector('[role="alert"]')?.textContent).toContain('合成新查询失败')
  })

  it('rejects a malformed ledger without displaying a fabricated entry', async () => {
    api.listInventory.mockResolvedValue(stockedInventory())
    api.listLogs.mockResolvedValueOnce({ items: null, total: 1 })
    await open(); await loaded(); button('流水').click()
    await vi.waitFor(() => expect(document.querySelector('.drawer-inner [role="alert"]')?.textContent).toContain('库存流水响应格式异常'))
    expect(document.querySelector('.drawer-inner')?.textContent).not.toContain('月度盘点差异（盘盈）')
  })

  it('counts only acknowledged adjustments in this page and reloads inventory after success', async () => {
    api.listInventory.mockResolvedValue(stockedInventory())
    api.adjust.mockResolvedValue({ beforeOnHand: 10, afterOnHand: 11, version: 5 })
    await open(); await loaded(); button('调整').click(); await nextTick(); button('确认提交调整').click()
    await vi.waitFor(() => expect(api.listInventory).toHaveBeenCalledTimes(2))
    expect(api.adjust).toHaveBeenCalledWith('201', { deltaOnHand: 1, version: 4, reason: '月度定期盘点差异（盘盈入库）' })
    expect(host.querySelectorAll('.stat-card')[2]?.textContent).toContain('本页已确认调整1')
    expect(host.textContent).not.toContain('今日调整流水')
    expect(ElMessage.success).toHaveBeenCalledTimes(1)
  })

  it('does not claim a successful version refresh after a conflict when the read failed', async () => {
    api.listInventory.mockResolvedValueOnce(stockedInventory()).mockRejectedValue(new Error('合成刷新失败'))
    api.adjust.mockRejectedValue({ code: 'ERR-006' })
    await open(); await loaded(); button('调整').click(); await nextTick(); button('确认提交调整').click()
    await vi.waitFor(() => expect(ElMessage.warning).toHaveBeenCalledWith('无法确认最新库存与版本，请重新查询后再打开调整'))
    expect(ElMessage.warning).not.toHaveBeenCalledWith(expect.stringContaining('已为您自动刷新'))
    expect(ElMessage.success).not.toHaveBeenCalled()
    expect(api.adjust).toHaveBeenCalledTimes(1)
    expect(host.querySelectorAll('.stat-card')[2]?.textContent).toContain('本页已确认调整0')
  })
})
