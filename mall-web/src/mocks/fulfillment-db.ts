/** 库存本地演示库，按合成 SKU 的 stockHint 推导初始现存/预占；与真实库存或订单库存事务无连接。 */
import { demoProductDetails } from '@/mocks/demo-data'
import type { InventoryAdjustInput, InventoryAdjustResult, InventoryRow } from '@/types/fulfillment'
import { delay } from '@/api/http'

const STORAGE_KEY = 'zg_admin_inventory_v1'

type DbState = {
  rows: InventoryRow[]
}

/** 用固定仓库和推导预占生成演示行；这些数量不是盘点、库存台账或真实预占记录。 */
function seed(): DbState {
  const rows: InventoryRow[] = []
  for (const p of demoProductDetails.filter((x) => x.skus.length)) {
    for (const sku of p.skus) {
      const reserved = Math.min(4, Math.max(0, Math.floor(sku.stockHint / 8)))
      const onHand = sku.stockHint + reserved
      rows.push({
        skuId: sku.id,
        skuCode: sku.code,
        productId: p.id,
        productTitle: p.title,
        specsText: Object.entries(sku.specs)
          .map(([k, v]) => `${k}:${v}`)
          .join(' / '),
        onHand,
        reserved,
        available: Math.max(0, onHand - reserved),
        warehouse: '华东一仓',
        updatedAt: new Date().toISOString(),
      })
    }
  }
  return { rows }
}

/** 本地无记录、解析失败或 rows 为空时重新播种，因此持久化空表不会保留为空。 */
function load(): DbState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return seed()
    const parsed = JSON.parse(raw) as DbState
    if (!parsed.rows?.length) return seed()
    return parsed
  } catch {
    return seed()
  }
}

function save() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(db))
}

let db = load()

function syncAvailable(row: InventoryRow) {
  row.available = Math.max(0, row.onHand - row.reserved)
  row.updatedAt = new Date().toISOString()
}

export async function listInventory(q?: string): Promise<InventoryRow[]> {
  await delay(200)
  let rows = [...db.rows]
  if (q?.trim()) {
    const key = q.trim().toLowerCase()
    rows = rows.filter(
      (r) =>
        r.skuCode.toLowerCase().includes(key) ||
        r.productTitle.toLowerCase().includes(key) ||
        r.skuId.includes(key) ||
        r.productId.includes(key),
    )
  }
  return rows.sort((a, b) => a.productTitle.localeCompare(b.productTitle, 'zh-CN'))
}

/** 校验原因、有限非零增量及现存不低于预占；成功更新本地行，并镜像到合成目录 SKU 的展示库存。 */
export async function adjustInventory(input: InventoryAdjustInput): Promise<InventoryAdjustResult> {
  await delay(240)
  const reason = input.reason.trim()
  if (!reason) throw new Error('调整原因必填')
  if (!Number.isFinite(input.delta) || input.delta === 0) throw new Error('调整量不能为 0')

  const row = db.rows.find((r) => r.skuId === input.skuId)
  if (!row) throw new Error('SKU 不存在')

  const before = {
    onHand: row.onHand,
    reserved: row.reserved,
    available: row.available,
  }

  const nextOnHand = row.onHand + input.delta
  if (nextOnHand < row.reserved) {
    throw new Error(`调整后现存 ${nextOnHand} 低于预占 ${row.reserved}，请先处理预占`)
  }
  if (nextOnHand < 0) throw new Error('现存不能为负')

  row.onHand = nextOnHand
  syncAvailable(row)

  // 只更新同一运行环境内合成目录的 stockHint，供前台演示；不是跨服务库存同步。
  const product = demoProductDetails.find((p) => p.id === row.productId)
  const sku = product?.skus.find((s) => s.id === row.skuId)
  if (sku) sku.stockHint = row.available

  save()
  return {
    before,
    after: { onHand: row.onHand, reserved: row.reserved, available: row.available },
    row: structuredClone(row),
  }
}

/** 根据当前合成目录重新生成本地库存行，不调用真实库存系统。 */
export function resetInventoryDemo() {
  db = seed()
  save()
}
