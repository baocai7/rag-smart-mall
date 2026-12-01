/** 后台目录的本地演示库：启动时从 localStorage 恢复或用合成商品播种；版本、上下架和索引重建均为模拟，不连接 MySQL/ES。 */
import { demoCategoryTree, demoProductDetails } from '@/mocks/demo-data'
import type {
  AdminBrand,
  AdminCategory,
  AdminProductDetail,
  AdminProductQuery,
  AdminProductRow,
  AdminSkuDraft,
  IndexSyncRow,
  ProductAdminStatus,
} from '@/types/admin-catalog'
import type { PageResult } from '@/types/catalog'
import { delay } from '@/api/http'

const STORAGE_KEY = 'zg_admin_catalog_v2'

type DbState = {
  brands: AdminBrand[]
  categories: AdminCategory[]
  products: AdminProductRow[]
  details: Record<string, AdminProductDetail>
  sync: IndexSyncRow[]
}

/** 展开合成分类树并生成排序与商品数；商品归属还使用 ID 前缀匹配，属于演示约定。 */
function flattenCategories(
  nodes: typeof demoCategoryTree,
  parentId?: string,
  acc: AdminCategory[] = [],
  sortBase = 0,
): AdminCategory[] {
  nodes.forEach((n, i) => {
    const count = demoProductDetails.filter(
      (p) => p.categoryId === n.id || p.categoryId.startsWith(n.id),
    ).length
    acc.push({
      id: n.id,
      name: n.name,
      parentId,
      sort: sortBase + i + 1,
      enabled: true,
      productCount: count,
    })
    if (n.children?.length) flattenCategories(n.children, n.id, acc, (sortBase + i + 1) * 10)
  })
  return acc
}

function toDetailRow(
  p: (typeof demoProductDetails)[number],
  status: ProductAdminStatus,
  mysqlVersion: number,
  esVersion: number,
  updatedAt: string,
): AdminProductDetail {
  return {
    id: p.id,
    title: p.title,
    brand: p.brand,
    categoryId: p.categoryId,
    categoryName: p.categoryName,
    cover: p.cover,
    images: [...p.images],
    sellingPoints: [...p.sellingPoints],
    description: p.description,
    usageSummary: p.usageSummary,
    status,
    mysqlVersion,
    esVersion,
    updatedAt,
    skus: p.skus.map((s) => ({ ...s, specs: { ...s.specs } })),
    specAxes: p.specAxes.map((a) => ({ name: a.name, values: [...a.values] })),
  }
}

function rowFromDetail(d: AdminProductDetail): AdminProductRow {
  const firstPrice = d.skus.find((s) => s.onSale)?.price || d.skus[0]?.price || '0.00'
  return {
    id: d.id,
    title: d.title,
    brand: d.brand,
    cover: d.cover || d.images[0] || '',
    categoryId: d.categoryId,
    categoryName: d.categoryName,
    skuCount: d.skus.length,
    status: d.status,
    mysqlVersion: d.mysqlVersion,
    esVersion: d.esVersion,
    updatedAt: d.updatedAt,
    price: firstPrice,
  }
}

function seed(): DbState {
  const categories = flattenCategories(demoCategoryTree)
  const brandNames = [...new Set(demoProductDetails.map((p) => p.brand))]
  const brands: AdminBrand[] = brandNames.map((name, i) => ({
    id: `b-${i + 1}`,
    name,
    sort: i + 1,
    enabled: true,
  }))

  const details: Record<string, AdminProductDetail> = {}
  const products: AdminProductRow[] = demoProductDetails.map((p, i) => {
    const status: ProductAdminStatus = p.onSale
      ? 'ON_SALE'
      : p.id === 'p-1009'
        ? 'OFF_SALE'
        : 'DRAFT'
    const mysqlVersion = 3 + (i % 3)
    const lag = i % 4 === 0 ? 1 : 0
    const updatedAt = new Date(Date.now() - i * 3600_000).toISOString()
    const detail = toDetailRow(p, status, mysqlVersion, mysqlVersion - lag, updatedAt)
    details[p.id] = detail
    return rowFromDetail(detail)
  })

  if (products[1] && details[products[1].id]) {
    products[1].status = 'PENDING_REVIEW'
    products[1].mysqlVersion += 1
    details[products[1].id].status = 'PENDING_REVIEW'
    details[products[1].id].mysqlVersion = products[1].mysqlVersion
  }

  const sync: IndexSyncRow[] = products.map((p) => ({
    productId: p.id,
    title: p.title,
    mysqlVersion: p.mysqlVersion,
    esVersion: p.esVersion,
    lastSyncedAt: p.mysqlVersion === p.esVersion ? p.updatedAt : null,
    jobStatus: p.mysqlVersion === p.esVersion ? 'SUCCESS' : 'IDLE',
  }))

  if (sync[2] && products[2] && details[products[2].id]) {
    sync[2] = {
      ...sync[2],
      jobStatus: 'FAILED',
      lastError: 'ES cluster timeout (demo)',
      esVersion: Math.max(0, sync[2].mysqlVersion - 2),
    }
    products[2].esVersion = sync[2].esVersion
    details[products[2].id].esVersion = sync[2].esVersion
  }

  return { brands, categories, products, details, sync }
}

/** 本地记录缺失、解析失败或缺少关键字段时回退种子；不是从服务端恢复。 */
function load(): DbState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return seed()
    const parsed = JSON.parse(raw) as DbState
    if (!parsed.details || !parsed.products) return seed()
    return parsed
  } catch {
    return seed()
  }
}

function save(state: DbState) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
}

let db = load()

function refreshCategoryCounts() {
  db.categories = db.categories.map((c) => ({
    ...c,
    productCount: db.products.filter(
      (p) => p.categoryId === c.id || p.categoryId.startsWith(c.id),
    ).length,
  }))
}

/** 用详情刷新演示列表行和索引对照记录；版本不一致时保留运行中状态，否则标记待同步。 */
function syncRowFromDetail(d: AdminProductDetail) {
  const idx = db.products.findIndex((p) => p.id === d.id)
  const row = rowFromDetail(d)
  if (idx >= 0) db.products[idx] = row
  else db.products.unshift(row)

  let s = db.sync.find((x) => x.productId === d.id)
  if (!s) {
    s = {
      productId: d.id,
      title: d.title,
      mysqlVersion: d.mysqlVersion,
      esVersion: d.esVersion,
      lastSyncedAt: null,
      jobStatus: 'IDLE',
    }
    db.sync.unshift(s)
  } else {
    s.title = d.title
    s.mysqlVersion = d.mysqlVersion
    if (s.esVersion !== d.mysqlVersion) s.jobStatus = s.jobStatus === 'RUNNING' ? 'RUNNING' : 'IDLE'
  }
}

/** 校验 SKU 编码、排序后的规格组合唯一性和价格格式；不进行真实库存或第三方定价校验。 */
function validateSkus(skus: AdminSkuDraft[]) {
  const codes = new Set<string>()
  const combos = new Set<string>()
  for (const sku of skus) {
    if (!sku.code.trim()) throw new Error('SKU 编码不能为空')
    if (codes.has(sku.code.trim())) throw new Error(`SKU 编码重复：${sku.code}`)
    codes.add(sku.code.trim())
    const combo = Object.entries(sku.specs)
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([k, v]) => `${k}=${v}`)
      .join('|')
    if (combos.has(combo)) throw new Error('存在重复的规格组合')
    combos.add(combo)
    if (!/^\d+(\.\d{1,2})?$/.test(sku.price)) throw new Error(`价格格式无效：${sku.price}`)
  }
}

export async function listBrands() {
  await delay(200)
  return [...db.brands].sort((a, b) => a.sort - b.sort)
}

/** 按 ID 更新或新增本地品牌并保存；返回排序后的品牌列表。 */
export async function saveBrand(input: Partial<AdminBrand> & { name: string }) {
  await delay(220)
  if (input.id) {
    const idx = db.brands.findIndex((b) => b.id === input.id)
    if (idx < 0) throw new Error('品牌不存在')
    db.brands[idx] = { ...db.brands[idx], ...input, name: input.name.trim() }
  } else {
    db.brands.push({
      id: `b-${Date.now().toString(36)}`,
      name: input.name.trim(),
      sort: input.sort ?? db.brands.length + 1,
      enabled: input.enabled ?? true,
    })
  }
  save(db)
  return listBrands()
}

export async function toggleBrand(id: string, enabled: boolean) {
  await delay(160)
  const b = db.brands.find((x) => x.id === id)
  if (!b) throw new Error('品牌不存在')
  b.enabled = enabled
  save(db)
  return b
}

export async function listCategories() {
  await delay(200)
  return [...db.categories].sort((a, b) => a.sort - b.sort)
}

/** 按 ID 更新或新增本地分类，重新估算引用商品数后保存；这里不检查父子关系是否成环。 */
export async function saveCategory(input: Partial<AdminCategory> & { name: string }) {
  await delay(220)
  if (input.id) {
    const idx = db.categories.findIndex((c) => c.id === input.id)
    if (idx < 0) throw new Error('分类不存在')
    db.categories[idx] = { ...db.categories[idx], ...input, name: input.name.trim() }
  } else {
    db.categories.push({
      id: `c-${Date.now().toString(36)}`,
      name: input.name.trim(),
      parentId: input.parentId,
      sort: input.sort ?? db.categories.length + 1,
      enabled: input.enabled ?? true,
      productCount: 0,
    })
  }
  refreshCategoryCounts()
  save(db)
  return listCategories()
}

/** 停用前检查本地商品数及直接子分类引用；只保护演示数据，不代表服务端分类规则。 */
export async function setCategoryEnabled(id: string, enabled: boolean) {
  await delay(180)
  const c = db.categories.find((x) => x.id === id)
  if (!c) throw new Error('分类不存在')
  if (!enabled && c.productCount > 0) {
    throw new Error(`分类「${c.name}」下仍有 ${c.productCount} 个商品，请先迁移或下架后再停用`)
  }
  const hasChildProducts = db.categories.some(
    (child) => child.parentId === id && child.productCount > 0,
  )
  if (!enabled && hasChildProducts) {
    throw new Error('子分类下仍有商品，无法停用')
  }
  c.enabled = enabled
  save(db)
  return c
}

export async function listAdminProducts(query: AdminProductQuery = {}): Promise<PageResult<AdminProductRow>> {
  await delay(260)
  const page = query.page || 1
  const size = query.size || 20
  let items = [...db.products]
  if (query.q?.trim()) {
    const q = query.q.trim().toLowerCase()
    items = items.filter(
      (p) => p.title.toLowerCase().includes(q) || p.brand.toLowerCase().includes(q) || p.id.includes(q),
    )
  }
  if (query.categoryId) {
    items = items.filter(
      (p) => p.categoryId === query.categoryId || p.categoryId.startsWith(query.categoryId!),
    )
  }
  if (query.status) {
    items = items.filter((p) => p.status === query.status)
  }
  items.sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt))
  const total = items.length
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total, page, size }
}

/** 返回详情深拷贝，避免编辑器未保存的输入直接污染库内对象；不存在则抛错。 */
export async function getAdminProduct(id: string): Promise<AdminProductDetail> {
  await delay(220)
  const d = db.details[id]
  if (!d) throw new Error('商品不存在')
  return structuredClone(d)
}

/** 立即创建并持久化空白演示草稿，包含初始 SKU；并非仅构造尚未入库的表单。 */
export async function createAdminProduct(): Promise<AdminProductDetail> {
  await delay(200)
  const id = `p-${Date.now().toString(36)}`
  const now = new Date().toISOString()
  const cat = db.categories.find((c) => !c.parentId && c.enabled) || db.categories[0]
  const brand = db.brands.find((b) => b.enabled)?.name || '未命名品牌'
  const detail: AdminProductDetail = {
    id,
    title: '',
    brand,
    categoryId: cat?.id || '',
    categoryName: cat?.name || '',
    cover: '',
    images: [],
    sellingPoints: [''],
    description: '',
    usageSummary: '',
    status: 'DRAFT',
    mysqlVersion: 1,
    esVersion: 0,
    updatedAt: now,
    skus: [
      {
        id: `sku-${Date.now().toString(36)}`,
        code: `${id.toUpperCase()}-A`,
        specs: { 规格: '默认' },
        price: '0.00',
        stockHint: 0,
        onSale: true,
      },
    ],
    specAxes: [{ name: '规格', values: ['默认'] }],
  }
  db.details[id] = detail
  syncRowFromDetail(detail)
  refreshCategoryCounts()
  save(db)
  return structuredClone(detail)
}

/** 校验并规范化草稿，每次成功保存提升模拟 MySQL 版本；ES 版本保持不动，可选择同时转待审核。 */
export async function saveAdminProduct(
  input: AdminProductDetail,
  opts?: { submitReview?: boolean },
): Promise<AdminProductDetail> {
  await delay(280)
  if (!input.title.trim()) throw new Error('标题不能为空')
  if (!input.categoryId) throw new Error('请选择分类')
  if (!input.brand.trim()) throw new Error('请选择或填写品牌')
  validateSkus(input.skus)

  const cat = db.categories.find((c) => c.id === input.categoryId)
  const existing = db.details[input.id]
  if (!existing) throw new Error('商品不存在')

  const next: AdminProductDetail = {
    ...structuredClone(input),
    title: input.title.trim(),
    brand: input.brand.trim(),
    categoryName: cat?.name || input.categoryName,
    cover: input.cover || input.images[0] || '',
    images: input.images.filter(Boolean),
    sellingPoints: input.sellingPoints.map((s) => s.trim()).filter(Boolean),
    description: input.description.trim(),
    usageSummary: input.usageSummary.trim(),
    mysqlVersion: existing.mysqlVersion + 1,
    esVersion: existing.esVersion,
    updatedAt: new Date().toISOString(),
    status: existing.status,
  }

  if (opts?.submitReview) {
    if (next.status !== 'DRAFT' && next.status !== 'OFF_SALE') {
      throw new Error('仅草稿/下架可提交审核')
    }
    next.status = 'PENDING_REVIEW'
  }

  db.details[input.id] = next
  syncRowFromDetail(next)
  refreshCategoryCounts()
  save(db)
  return structuredClone(next)
}

/** 按当前状态限制提交/上架/下架；上架和下架提升模拟主库版本，不直接同步索引版本。 */
export async function transitionProduct(id: string, action: 'submit' | 'publish' | 'off') {
  await delay(220)
  const p = db.products.find((x) => x.id === id)
  const d = db.details[id]
  if (!p || !d) throw new Error('商品不存在')
  if (action === 'submit') {
    if (p.status !== 'DRAFT' && p.status !== 'OFF_SALE') throw new Error('仅草稿/下架可提交审核')
    p.status = 'PENDING_REVIEW'
    d.status = 'PENDING_REVIEW'
  } else if (action === 'publish') {
    if (p.status !== 'PENDING_REVIEW' && p.status !== 'OFF_SALE') {
      throw new Error('当前状态不可上架')
    }
    if (p.skuCount <= 0 || !d.skus.some((s) => s.onSale)) {
      throw new Error('无可用 SKU，不可上架')
    }
    p.status = 'ON_SALE'
    d.status = 'ON_SALE'
    p.mysqlVersion += 1
    d.mysqlVersion = p.mysqlVersion
  } else {
    if (p.status !== 'ON_SALE') throw new Error('仅在售商品可下架')
    p.status = 'OFF_SALE'
    d.status = 'OFF_SALE'
    p.mysqlVersion += 1
    d.mysqlVersion = p.mysqlVersion
  }
  p.updatedAt = new Date().toISOString()
  d.updatedAt = p.updatedAt
  const s = db.sync.find((x) => x.productId === id)
  if (s) {
    s.mysqlVersion = p.mysqlVersion
    if (s.esVersion !== s.mysqlVersion) s.jobStatus = 'IDLE'
  }
  save(db)
  return p
}

export async function listIndexSync(q?: string): Promise<IndexSyncRow[]> {
  await delay(220)
  let rows = db.sync.map((s) => {
    const p = db.products.find((x) => x.id === s.productId)
    return {
      ...s,
      title: p?.title || s.title,
      mysqlVersion: p?.mysqlVersion ?? s.mysqlVersion,
    }
  })
  if (q?.trim()) {
    const key = q.trim().toLowerCase()
    rows = rows.filter((r) => r.productId.includes(key) || r.title.toLowerCase().includes(key))
  }
  return rows
}

/** 先标记 RUNNING，延迟后将本地索引版本追平主库版本并清除错误；不执行真实索引写入。 */
export async function rebuildIndex(productId: string) {
  await delay(120)
  const row = db.sync.find((x) => x.productId === productId)
  const p = db.products.find((x) => x.id === productId)
  const d = db.details[productId]
  if (!row || !p || !d) throw new Error('同步记录不存在')
  row.jobStatus = 'RUNNING'
  save(db)

  await delay(700)
  row.esVersion = p.mysqlVersion
  row.mysqlVersion = p.mysqlVersion
  p.esVersion = p.mysqlVersion
  d.esVersion = p.mysqlVersion
  row.lastSyncedAt = new Date().toISOString()
  row.jobStatus = 'SUCCESS'
  row.lastError = undefined
  save(db)
  return row
}

/** 全部记录先置运行中，延迟后一次更新为成功；这是本地演示，没有分布式任务调度。 */
export async function rebuildAllIndex() {
  await delay(150)
  db.sync.forEach((r) => {
    r.jobStatus = 'RUNNING'
  })
  save(db)
  await delay(900)
  db.sync = db.sync.map((r) => {
    const p = db.products.find((x) => x.id === r.productId)
    const d = db.details[r.productId]
    const ver = p?.mysqlVersion ?? r.mysqlVersion
    if (p) p.esVersion = ver
    if (d) d.esVersion = ver
    return {
      ...r,
      mysqlVersion: ver,
      esVersion: ver,
      lastSyncedAt: new Date().toISOString(),
      jobStatus: 'SUCCESS' as const,
      lastError: undefined,
    }
  })
  save(db)
  return listIndexSync()
}

/** 用种子替换当前演示状态并写回本地存储；仅定义重置能力，本次注释工作不调用。 */
export function resetAdminCatalogDemo() {
  db = seed()
  save(db)
}
