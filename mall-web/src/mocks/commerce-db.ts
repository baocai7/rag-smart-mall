/** 前台交易本地模拟：localStorage 保存资料、地址、购物车、预览与订单；目录库存只在内存中改写，没有数据库事务、持久库存锁或真实支付。 */
import { demoProductDetails } from '@/mocks/demo-data'
import type {
  AddressSnapshot,
  AfterSaleType,
  CartLine,
  CreateAddressInput,
  CreateOrderPayload,
  Order,
  OrderItem,
  OrderStatus,
  UpdateAddressInput,
  UserAddress,
} from '@/types/commerce'
import { DEMO_REGIONS } from '@/utils/regions'
import { delay } from '@/api/http'

const CART_KEY = 'zg_cart_v1'
const GUEST_CART_KEY = 'zg_guest_cart_v1'
const ADDR_KEY = 'zg_addr_v2'
const PROFILE_KEY = 'zg_profile_v1'
const ORDER_KEY = 'zg_orders_v1'
const PREVIEW_KEY = 'zg_preview_v1'

type StoredAddress = {
  id: string
  receiver: string
  phone: string
  provinceCode: string
  cityCode: string
  districtCode: string
  detail: string
  addressLabel: string | null
  isDefault: boolean
}

type StoredProfile = {
  id: string
  username: string
  nickname: string
  mobileMasked: string
  status: string
  version: number
}

type PreviewRecord = {
  previewToken: string
  userId: string
  addressId?: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: OrderItem[]
  invalidLines: Array<{ cartLineId: string; message: string }>
  /** 模拟预览过期检查用的 Unix 毫秒数，不是服务端租约。 */
  expiresAt: number
}

function uid(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`
}

function money(n: number) {
  return n.toFixed(2)
}

/** 仅捕获存储读取/JSON 解析错误并返回默认值；类型断言不验证存储内容的结构。 */
function read<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return fallback
    return JSON.parse(raw) as T
  } catch {
    return fallback
  }
}

function write<T>(key: string, value: T) {
  localStorage.setItem(key, JSON.stringify(value))
}

function cartKey(userId: string | null) {
  return userId ? `${CART_KEY}:${userId}` : GUEST_CART_KEY
}

function addrKey(userId: string) {
  return `${ADDR_KEY}:${userId}`
}

function profileKey(userId: string) {
  return `${PROFILE_KEY}:${userId}`
}

function maskReceiver(name: string) {
  const trimmed = name.trim()
  if (!trimmed) return '*'
  if (trimmed.length === 1) return `${trimmed}*`
  return `${trimmed[0]}${'*'.repeat(trimmed.length - 1)}`
}

function maskPhoneNumber(phone: string) {
  const digits = phone.replace(/\D/g, '')
  if (digits.length !== 11) return '***'
  return `${digits.slice(0, 3)}****${digits.slice(7)}`
}

function maskDetail(detail: string) {
  const trimmed = detail.trim()
  if (trimmed.length <= 3) return '***'
  const keep = Math.min(4, trimmed.length)
  return `${trimmed.slice(0, keep)}***`
}

/** 返回列表用脱敏字段；原始地址仍在本地保存，脱敏视图不能直接作为编辑提交值。 */
function toAddressView(addr: StoredAddress): UserAddress {
  return {
    id: addr.id,
    receiverMasked: maskReceiver(addr.receiver),
    phoneMasked: maskPhoneNumber(addr.phone),
    provinceCode: addr.provinceCode,
    cityCode: addr.cityCode,
    districtCode: addr.districtCode,
    detailMasked: maskDetail(addr.detail),
    addressLabel: addr.addressLabel,
    isDefault: addr.isDefault,
  }
}

/** 从未脱敏的存储地址生成订单地址快照，地区展示名称只覆盖 DEMO_REGIONS 的有限集合。 */
function toSnapshot(addr: StoredAddress): AddressSnapshot {
  const region = DEMO_REGIONS.find(
    (item) =>
      item.provinceCode === addr.provinceCode &&
      item.cityCode === addr.cityCode &&
      item.districtCode === addr.districtCode,
  )
  const [province = addr.provinceCode, city = addr.cityCode, district = addr.districtCode] = (
    region?.label || ''
  ).split(/\s+/)
  return {
    receiver: addr.receiver,
    phone: addr.phone,
    province,
    city,
    district,
    detail: addr.detail,
  }
}

/** 首次或空列表时自动补一条合成地址；因此删到空后再次查询会重新出现示例地址。 */
function ensureSeedAddresses(userId: string): StoredAddress[] {
  const key = addrKey(userId)
  let list = read<StoredAddress[]>(key, [])
  if (!list.length) {
    const seed = DEMO_REGIONS[2]
    list = [
      {
        id: uid('addr'),
        receiver: '张同学',
        phone: '13800138000',
        provinceCode: seed.provinceCode,
        cityCode: seed.cityCode,
        districtCode: seed.districtCode,
        detail: '张江路 88 号 智购演示园区 A座',
        addressLabel: '公司',
        isDefault: true,
      },
    ]
    write(key, list)
  }
  return list
}

export function ensureMockProfile(userId: string, username: string, phone?: string): StoredProfile {
  const key = profileKey(userId)
  const existing = read<StoredProfile | null>(key, null)
  if (existing) return existing
  const digits = (phone || '').replace(/\D/g, '')
  const profile: StoredProfile = {
    id: userId,
    username,
    nickname: username,
    mobileMasked: digits.length === 11 ? maskPhoneNumber(digits) : '未绑定',
    status: 'ACTIVE',
    version: 1,
  }
  write(key, profile)
  return profile
}

export async function dbGetProfile(userId: string, username: string) {
  await delay(80)
  return ensureMockProfile(userId, username)
}

/** 模拟版本冲突与昵称长度校验，成功只递增本地资料版本，不访问真实账户服务。 */
export async function dbUpdateProfile(userId: string, username: string, nickname: string, version: number) {
  await delay(120)
  const current = ensureMockProfile(userId, username)
  if (current.version !== version) {
    throw Object.assign(new Error('资料版本冲突'), { code: 'CONFLICT', status: 409 })
  }
  const trimmed = nickname.trim()
  if (!trimmed || trimmed.length > 64) {
    throw Object.assign(new Error('昵称需为 1–64 个字符'), { code: 'VALIDATION', status: 422 })
  }
  const next: StoredProfile = {
    ...current,
    nickname: trimmed,
    version: current.version + 1,
  }
  write(profileKey(userId), next)
  return next
}

/** 每次读取按合成目录重新检查上下架、SKU 与展示库存，更新单价和失效提示；不会预占库存。 */
function revalidateLine(line: CartLine): CartLine {
  const product = demoProductDetails.find((p) => p.id === line.productId)
  if (!product || !product.onSale) {
    return {
      ...line,
      issue: 'OFF_SALE',
      issueMessage: '商品已下架，无法结算',
    }
  }
  const sku = product.skus.find((s) => s.id === line.skuId)
  if (!sku || !sku.onSale) {
    return {
      ...line,
      issue: 'OFF_SALE',
      issueMessage: '规格不可售',
      unitPrice: sku?.price || line.unitPrice,
    }
  }
  if (sku.stockHint < line.quantity) {
    return {
      ...line,
      unitPrice: sku.price,
      stockHint: sku.stockHint,
      issue: 'OUT_OF_STOCK',
      issueMessage: `库存不足（可售约 ${sku.stockHint}）`,
    }
  }
  return {
    ...line,
    unitPrice: sku.price,
    title: product.title,
    brand: product.brand,
    cover: product.cover,
    stockHint: sku.stockHint,
    issue: null,
    issueMessage: undefined,
  }
}

function getCart(userId: string | null): CartLine[] {
  const lines = read<CartLine[]>(cartKey(userId), [])
  return lines.map(revalidateLine)
}

function saveCart(userId: string | null, lines: CartLine[]) {
  write(cartKey(userId), lines)
}

function specsText(specs: Record<string, string>) {
  return Object.entries(specs)
    .map(([k, v]) => `${k}:${v}`)
    .join(' / ')
}

export async function dbGetCart(userId: string | null) {
  await delay(180)
  return getCart(userId)
}

/** 查找在售商品/SKU后合并同 SKU 数量，上限 99；再次校验可把累加后库存不足的行标为失效。 */
export async function dbAddCart(
  userId: string | null,
  payload: { productId?: string; skuId: string; quantity: number },
) {
  await delay(200)
  const product = payload.productId
    ? demoProductDetails.find((p) => p.id === payload.productId && p.onSale)
    : demoProductDetails.find((p) => p.onSale && p.skus.some((s) => s.id === payload.skuId && s.onSale))
  if (!product) throw new Error('商品不存在或已下架')
  const sku = product.skus.find((s) => s.id === payload.skuId && s.onSale)
  if (!sku) throw new Error('规格不可售')
  if (sku.stockHint < payload.quantity) throw new Error('库存不足')

  const lines = getCart(userId)
  const existed = lines.find((l) => l.skuId === payload.skuId)
  if (existed) {
    existed.quantity = Math.min(99, existed.quantity + payload.quantity)
    existed.selected = true
  } else {
    lines.push({
      id: sku.id,
      productId: product.id,
      skuId: sku.id,
      title: product.title,
      brand: product.brand,
      cover: product.cover,
      specsText: specsText(sku.specs),
      unitPrice: sku.price,
      quantity: payload.quantity,
      selected: true,
      issue: null,
    })
  }
  const next = lines.map(revalidateLine)
  saveCart(userId, next)
  return next
}

export async function dbUpdateCartLine(
  userId: string | null,
  skuId: string,
  patch: { quantity?: number; selected?: boolean },
) {
  await delay(120)
  const lines = getCart(userId)
  const line = lines.find((l) => l.skuId === skuId || l.id === skuId)
  if (!line) throw new Error('购物车行不存在')
  if (patch.quantity != null) line.quantity = Math.max(1, Math.min(99, patch.quantity))
  if (patch.selected != null) line.selected = patch.selected
  const next = lines.map(revalidateLine)
  saveCart(userId, next)
  return next
}

export async function dbRemoveCartLine(userId: string | null, lineId: string) {
  await delay(120)
  const next = getCart(userId)
    .filter((l) => l.skuId !== lineId && l.id !== lineId)
    .map(revalidateLine)
  saveCart(userId, next)
  return next
}

export async function dbSelectAll(userId: string | null, selected: boolean) {
  await delay(80)
  const next = getCart(userId).map((l) => ({ ...l, selected }))
  saveCart(userId, next.map(revalidateLine))
  return getCart(userId)
}

/** 按 SKU 将游客数量合并到登录车并重新校验，再清空游客车；多次本地写入不具备原子性。 */
export async function dbMergeGuestCart(userId: string) {
  await delay(100)
  const guest = getCart(null)
  if (!guest.length) return getCart(userId)
  const userLines = getCart(userId)
  for (const g of guest) {
    const hit = userLines.find((u) => u.skuId === g.skuId)
    if (hit) hit.quantity = Math.min(99, hit.quantity + g.quantity)
    else userLines.push({ ...g, id: g.skuId })
  }
  saveCart(userId, userLines.map(revalidateLine))
  saveCart(null, [])
  return getCart(userId)
}

export async function dbListAddresses(userId: string) {
  await delay(120)
  return ensureSeedAddresses(userId).map(toAddressView)
}

/** 规范化输入并在设为默认时撤销其它默认标记；仅写本地存储，没有服务端地址校验。 */
export async function dbCreateAddress(userId: string, input: CreateAddressInput) {
  await delay(160)
  const list = ensureSeedAddresses(userId)
  const makeDefault = input.isDefault === true || list.length === 0
  if (makeDefault) list.forEach((a) => (a.isDefault = false))
  const created: StoredAddress = {
    id: uid('addr'),
    receiver: input.receiver.trim(),
    phone: input.phone.trim(),
    provinceCode: input.provinceCode.trim(),
    cityCode: input.cityCode.trim(),
    districtCode: input.districtCode.trim(),
    detail: input.detail.trim(),
    addressLabel: input.addressLabel?.trim() || null,
    isDefault: makeDefault,
  }
  list.push(created)
  write(addrKey(userId), list)
  return toAddressView(created)
}

/** 按 ID 更新原始字段并保持原有默认标记；设默认由单独入口执行。 */
export async function dbUpdateAddress(userId: string, addressId: string, input: UpdateAddressInput) {
  await delay(160)
  const list = ensureSeedAddresses(userId)
  const idx = list.findIndex((a) => a.id === addressId)
  if (idx < 0) throw new Error('地址不存在')
  const existing = list[idx]
  list[idx] = {
    ...existing,
    receiver: input.receiver.trim(),
    phone: input.phone.trim(),
    provinceCode: input.provinceCode.trim(),
    cityCode: input.cityCode.trim(),
    districtCode: input.districtCode.trim(),
    detail: input.detail.trim(),
    addressLabel: input.addressLabel?.trim() || null,
  }
  write(addrKey(userId), list)
  return toAddressView(list[idx])
}

export async function dbSetDefaultAddress(userId: string, addressId: string) {
  await delay(100)
  const list = ensureSeedAddresses(userId)
  const target = list.find((a) => a.id === addressId)
  if (!target) throw new Error('地址不存在')
  list.forEach((a) => {
    a.isDefault = a.id === addressId
  })
  write(addrKey(userId), list)
  return toAddressView(target)
}

/** 删除指定本地地址；若余下记录都不是默认则把首条设为默认，空表查询后仍可能重新播种。 */
export async function dbDeleteAddress(userId: string, id: string) {
  await delay(120)
  let list = ensureSeedAddresses(userId).filter((a) => a.id !== id)
  if (list.length && !list.some((a) => a.isDefault)) list[0].isDefault = true
  write(addrKey(userId), list)
}

/** @deprecated */
export async function dbSaveAddress(userId: string, input: CreateAddressInput & { id?: string }) {
  if (input.id) {
    await dbUpdateAddress(userId, input.id, input)
  } else {
    await dbCreateAddress(userId, input)
  }
  return dbListAddresses(userId)
}

function lineToOrderItem(line: CartLine): OrderItem {
  const amount = money(Number(line.unitPrice) * line.quantity)
  return {
    productId: line.productId,
    skuId: line.skuId,
    title: line.title,
    cover: line.cover,
    specsText: line.specsText,
    unitPrice: line.unitPrice,
    quantity: line.quantity,
    amount,
  }
}

/** 检查地址与勾选行，对有效项计算演示金额、零运费和 10 分钟预览；仅全部有效且非空时发 token，不锁库存。 */
export async function dbPreviewCheckout(
  userId: string,
  addressId: string,
): Promise<{
  ready: boolean
  previewToken: string | null
  expiresAt: string
  addressId: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: OrderItem[]
  invalidLines: Array<{ cartLineId: string; skuId: string; code?: string; message: string }>
}> {
  await delay(220)
  if (!addressId) throw Object.assign(new Error('请选择收货地址'), { status: 422, code: 'VALIDATION' })
  const addresses = ensureSeedAddresses(userId)
  if (!addresses.some((item) => item.id === addressId)) {
    throw Object.assign(new Error('收货地址不存在'), { status: 404, code: 'NOT_FOUND' })
  }

  const selected = getCart(userId).filter((l) => l.selected)
  if (!selected.length) {
    throw Object.assign(new Error('请先勾选要结算的商品'), { status: 409, code: 'CONFLICT' })
  }

  const invalidLines = selected
    .filter((l) => l.issue)
    .map((l) => ({
      cartLineId: l.id,
      skuId: l.skuId,
      code: l.issue === 'OFF_SALE' ? 'PRODUCT_OFF_SALE' : 'OUT_OF_STOCK',
      message: l.issueMessage || '不可结算',
    }))

  const valid = selected.filter((l) => !l.issue).map(revalidateLine)
  const stillInvalid = valid.filter((l) => l.issue)
  for (const l of stillInvalid) {
    invalidLines.push({
      cartLineId: l.id,
      skuId: l.skuId,
      code: l.issue === 'OFF_SALE' ? 'PRODUCT_OFF_SALE' : 'OUT_OF_STOCK',
      message: l.issueMessage || '不可结算',
    })
  }

  const okItems = valid.filter((l) => !l.issue).map(lineToOrderItem)
  const goodsAmount = money(okItems.reduce((s, i) => s + Number(i.amount), 0))
  const freightAmount = '0.00'
  const ready = invalidLines.length === 0 && okItems.length > 0
  const previewToken = ready ? uid('prev') : null
  const expiresAt = new Date(Date.now() + 10 * 60 * 1000).toISOString()
  if (previewToken) {
    const preview: PreviewRecord = {
      previewToken,
      userId,
      goodsAmount,
      freightAmount,
      payAmount: goodsAmount,
      items: okItems,
      invalidLines: [],
      expiresAt: Date.now() + 10 * 60 * 1000,
    }
    const map = read<Record<string, PreviewRecord>>(PREVIEW_KEY, {})
    map[previewToken] = preview
    write(PREVIEW_KEY, map)
  }
  return {
    ready,
    previewToken,
    expiresAt,
    addressId,
    goodsAmount,
    freightAmount,
    payAmount: goodsAmount,
    items: okItems,
    invalidLines,
  }
}

function allOrders(): Order[] {
  return read<Order[]>(ORDER_KEY, [])
}

function saveOrders(orders: Order[]) {
  write(ORDER_KEY, orders)
}

/** 先按用户+幂等键回放既有订单，再验证预览有效期与当前展示库存；移除已购车行、减少内存库存并存订单，多步没有事务保护。 */
export async function dbCreateOrder(userId: string, payload: CreateOrderPayload): Promise<Order> {
  await delay(280)
  const orders = allOrders()
  const replay = orders.find((o) => o.userId === userId && o.idempotencyKey === payload.idempotencyKey)
  if (replay) return replay

  const previews = read<Record<string, PreviewRecord>>(PREVIEW_KEY, {})
  const preview = previews[payload.previewToken]
  if (!preview || preview.userId !== userId) throw new Error('结算预览已失效，请返回购物车重试')
  if (preview.expiresAt < Date.now()) throw new Error('结算预览已过期，请重新确认')
  if (!preview.items.length || preview.invalidLines.length) {
    throw new Error('存在不可结算商品，请返回购物车处理')
  }

  const addresses = ensureSeedAddresses(userId)
  const address = addresses.find((a) => a.id === payload.addressId)
  if (!address) throw new Error('请选择收货地址')

  // 建单时复查当前内存中的演示库存；预览和建单之间没有持久化库存锁。
  for (const item of preview.items) {
    const product = demoProductDetails.find((p) => p.id === item.productId)
    const sku = product?.skus.find((s) => s.id === item.skuId)
    if (!product?.onSale || !sku?.onSale || sku.stockHint < item.quantity) {
      throw new Error(`库存变化：${item.title} 暂不可下单`)
    }
  }

  const now = new Date().toISOString()
  const order: Order = {
    id: uid('ord'),
    orderNo: `ZG${Date.now()}`,
    userId,
    status: 'PENDING_PAYMENT',
    createdAt: now,
    updatedAt: now,
    remark: payload.remark || '',
    goodsAmount: preview.goodsAmount,
    freightAmount: preview.freightAmount,
    payAmount: preview.payAmount,
    addressSnapshot: toSnapshot(address),
    items: preview.items,
    timeline: [
      { status: 'PENDING_PAYMENT', label: '订单已创建，待支付', at: now, actor: 'system' },
    ],
    idempotencyKey: payload.idempotencyKey,
  }

  // Deduct selected cart lines that were ordered
  const skuSet = new Set(preview.items.map((i) => i.skuId))
  const remain = getCart(userId).filter((l) => !(l.selected && skuSet.has(l.skuId)))
  saveCart(userId, remain)

  // 只减少当前模块合成目录的 stockHint；刷新页面后该内存变化不会随订单一起恢复。
  for (const item of preview.items) {
    const product = demoProductDetails.find((p) => p.id === item.productId)
    const sku = product?.skus.find((s) => s.id === item.skuId)
    if (sku) sku.stockHint = Math.max(0, sku.stockHint - item.quantity)
  }

  orders.unshift(order)
  saveOrders(orders)
  delete previews[payload.previewToken]
  write(PREVIEW_KEY, previews)
  return order
}

/** 非待支付直接返回原订单；失败只写时间线后抛错，成功立即转拣货，不调用支付渠道。 */
export async function dbMockPay(userId: string, orderId: string, succeed = true): Promise<Order> {
  await delay(400)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId && o.userId === userId)
  if (!order) throw new Error('订单不存在')
  if (order.status !== 'PENDING_PAYMENT') {
    // Idempotent replay
    return order
  }
  if (!succeed) {
    order.updatedAt = new Date().toISOString()
    order.timeline.push({
      status: 'PAY_FAILED',
      label: '模拟支付失败',
      at: order.updatedAt,
      actor: 'payment-mock',
    })
    saveOrders(orders)
    throw new Error('模拟支付失败，请重试')
  }
  const now = new Date().toISOString()
  order.status = 'PAID'
  order.paidAt = now
  order.updatedAt = now
  order.timeline.push({ status: 'PAID', label: '支付成功', at: now, actor: 'payment-mock' })
  // Demo auto pick
  order.status = 'PICKING'
  order.timeline.push({ status: 'PICKING', label: '仓库拣货中', at: now, actor: 'warehouse' })
  saveOrders(orders)
  return order
}

/** 仅待支付可取消，恢复当前内存中合成 SKU 的展示库存并保存订单；不是服务端释放库存预占。 */
export async function dbCancelOrder(userId: string, orderId: string): Promise<Order> {
  await delay(200)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId && o.userId === userId)
  if (!order) throw new Error('订单不存在')
  if (order.status !== 'PENDING_PAYMENT') throw new Error('当前状态不可取消')
  const now = new Date().toISOString()
  order.status = 'CANCELLED'
  order.updatedAt = now
  order.timeline.push({ status: 'CANCELLED', label: '用户取消订单，已释放预占', at: now, actor: 'user' })
  // restore stock
  for (const item of order.items) {
    const product = demoProductDetails.find((p) => p.id === item.productId)
    const sku = product?.skus.find((s) => s.id === item.skuId)
    if (sku) sku.stockHint += item.quantity
  }
  saveOrders(orders)
  return order
}

/** 仅允许当前用户的已发货订单变为完成，并追加本地时间线。 */
export async function dbConfirmReceive(userId: string, orderId: string): Promise<Order> {
  await delay(200)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId && o.userId === userId)
  if (!order) throw new Error('订单不存在')
  if (order.status !== 'SHIPPED') throw new Error('仅已发货订单可确认收货')
  const now = new Date().toISOString()
  order.status = 'COMPLETED'
  order.updatedAt = now
  order.timeline.push({ status: 'COMPLETED', label: '用户确认收货', at: now, actor: 'user' })
  saveOrders(orders)
  return order
}

export type AfterSaleInput = {
  type: AfterSaleType
  reason: string
  description: string
  skuIds: string[]
}

export type AfterSaleResult = {
  ticketNo: string
  order: Order
}

/** 检查状态和基本输入后生成演示单号、写订单时间线；不保存完整售后单，不发起实际退款或凭证上传。 */
export async function dbApplyAfterSale(
  userId: string,
  orderId: string,
  input: AfterSaleInput,
): Promise<AfterSaleResult> {
  await delay(320)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId && o.userId === userId)
  if (!order) throw new Error('订单不存在')
  if (!['PAID', 'PICKING', 'SHIPPED', 'COMPLETED', 'AFTER_SALE'].includes(order.status)) {
    throw new Error('当前状态不可申请售后')
  }
  if (!input.skuIds.length) throw new Error('请选择售后商品')
  if (!input.reason.trim()) throw new Error('请选择申请原因')
  if (input.description.trim().length < 10) throw new Error('问题描述至少 10 个字')
  const now = new Date()
  const ticketNo =
    `AS${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}` +
    `-${String(Math.floor(Math.random() * 9000) + 1000)}`
  const typeLabel = input.type === 'REFUND_ONLY' ? '仅退款' : '退货退款'
  order.status = 'AFTER_SALE'
  order.updatedAt = now.toISOString()
  order.timeline.push({
    status: 'AFTER_SALE',
    label: `售后申请 ${ticketNo}（${typeLabel} · ${input.reason}）`,
    at: order.updatedAt,
    actor: 'user',
  })
  saveOrders(orders)
  return { ticketNo, order }
}

export type ShipOrderInput = {
  company?: string
  trackingNo?: string
}

/** userId 为 null 时供后台演示跨用户选单；只生成本地物流字段和轨迹，不是授权或真实物流查询。 */
export async function dbShipOrder(
  userId: string | null,
  orderId: string,
  input: ShipOrderInput = {},
): Promise<Order> {
  await delay(200)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId && (userId == null || o.userId === userId))
  if (!order) throw new Error('订单不存在')
  if (order.status !== 'PAID' && order.status !== 'PICKING') throw new Error('当前状态不可发货')
  const now = new Date().toISOString()
  order.status = 'SHIPPED'
  order.updatedAt = now
  order.shipment = {
    company: (input.company || '智购演示快递').trim(),
    trackingNo: (input.trackingNo || `YT${Date.now().toString().slice(-10)}`).trim(),
    events: [
      { status: 'SHIPPED', label: '已揽收', at: now },
      { status: 'IN_TRANSIT', label: '运输中', at: now },
    ],
  }
  order.timeline.push({
    status: 'SHIPPED',
    label: `已发货 ${order.shipment.company} ${order.shipment.trackingNo}`,
    at: now,
    actor: 'warehouse',
  })
  saveOrders(orders)
  return order
}

/** 供后台演示把 PAID 转为 PICKING；按订单 ID 查询，不在数据层认证仓库操作者。 */
export async function dbStartPicking(orderId: string): Promise<Order> {
  await delay(180)
  const orders = allOrders()
  const order = orders.find((o) => o.id === orderId)
  if (!order) throw new Error('订单不存在')
  if (order.status !== 'PAID') throw new Error('仅已支付订单可进入拣货')
  const now = new Date().toISOString()
  order.status = 'PICKING'
  order.updatedAt = now
  order.timeline.push({ status: 'PICKING', label: '仓库开始拣货', at: now, actor: 'warehouse' })
  saveOrders(orders)
  return order
}

export type FulfillmentQuery = {
  warehouse?: string
  priority?: string
  q?: string
}

/** 筛选本地已支付/拣货订单，先按优先级再按支付或创建时间排序，不分页。 */
export async function dbListFulfillmentQueue(query: FulfillmentQuery = {}): Promise<Order[]> {
  await delay(200)
  let list = allOrders().filter((o) => o.status === 'PAID' || o.status === 'PICKING')
  if (query.warehouse) list = list.filter((o) => o.warehouse === query.warehouse)
  if (query.priority) list = list.filter((o) => o.priority === query.priority)
  if (query.q?.trim()) {
    const q = query.q.trim().toLowerCase()
    list = list.filter(
      (o) =>
        o.orderNo.toLowerCase().includes(q) ||
        o.id.toLowerCase().includes(q) ||
        o.addressSnapshot.receiver.includes(q),
    )
  }
  return list.sort((a, b) => {
    const rank = { HIGH: 0, NORMAL: 1, LOW: 2 }
    const pa = rank[a.priority || 'NORMAL']
    const pb = rank[b.priority || 'NORMAL']
    if (pa !== pb) return pa - pb
    return +new Date(a.paidAt || a.createdAt) - +new Date(b.paidAt || b.createdAt)
  })
}

/** 当前本地库没有待履约订单时补充 PAID/PICKING 合成订单，供后台演示，不是真实订单来源。 */
export function ensureFulfillmentDemoOrders() {
  const orders = allOrders()
  if (orders.some((o) => o.status === 'PAID' || o.status === 'PICKING')) return
  const p = demoProductDetails[0]
  const sku = p.skus[0]
  const now = Date.now()
  const demo: Order[] = [
    {
      id: `ord_ful_${now.toString(36)}_a`,
      orderNo: `ZG${String(now).slice(-10)}A`,
      userId: 'u-demo-001',
      status: 'PAID',
      createdAt: new Date(now - 7200_000).toISOString(),
      updatedAt: new Date(now - 7000_000).toISOString(),
      paidAt: new Date(now - 7000_000).toISOString(),
      remark: '',
      goodsAmount: sku.price,
      freightAmount: '0.00',
      payAmount: sku.price,
      addressSnapshot: {
        receiver: '李同学',
        phone: '139****8001',
        province: '浙江省',
        city: '杭州市',
        district: '西湖区',
        detail: '文三路 100 号',
      },
      items: [
        {
          productId: p.id,
          skuId: sku.id,
          title: p.title,
          cover: p.cover,
          specsText: Object.entries(sku.specs)
            .map(([k, v]) => `${k}:${v}`)
            .join(' / '),
          unitPrice: sku.price,
          quantity: 1,
          amount: sku.price,
        },
      ],
      timeline: [
        {
          status: 'PAID',
          label: '支付成功',
          at: new Date(now - 7000_000).toISOString(),
          actor: 'payment-mock',
        },
      ],
      idempotencyKey: `seed-a-${now}`,
      warehouse: '华东一仓',
      priority: 'HIGH',
    },
    {
      id: `ord_ful_${now.toString(36)}_b`,
      orderNo: `ZG${String(now).slice(-10)}B`,
      userId: 'u-demo-001',
      status: 'PICKING',
      createdAt: new Date(now - 10800_000).toISOString(),
      updatedAt: new Date(now - 3600_000).toISOString(),
      paidAt: new Date(now - 10000_000).toISOString(),
      remark: '尽快发货',
      goodsAmount: '459.00',
      freightAmount: '0.00',
      payAmount: '459.00',
      addressSnapshot: {
        receiver: '王同学',
        phone: '137****6622',
        province: '上海市',
        city: '上海市',
        district: '浦东新区',
        detail: '张江路 88 号',
      },
      items: [
        {
          productId: demoProductDetails[1].id,
          skuId: demoProductDetails[1].skus[0].id,
          title: demoProductDetails[1].title,
          cover: demoProductDetails[1].cover,
          specsText: Object.entries(demoProductDetails[1].skus[0].specs)
            .map(([k, v]) => `${k}:${v}`)
            .join(' / '),
          unitPrice: demoProductDetails[1].skus[0].price,
          quantity: 1,
          amount: demoProductDetails[1].skus[0].price,
        },
      ],
      timeline: [
        {
          status: 'PAID',
          label: '支付成功',
          at: new Date(now - 10000_000).toISOString(),
        },
        {
          status: 'PICKING',
          label: '仓库拣货中',
          at: new Date(now - 3600_000).toISOString(),
          actor: 'warehouse',
        },
      ],
      idempotencyKey: `seed-b-${now}`,
      warehouse: '华东一仓',
      priority: 'NORMAL',
    },
  ]
  saveOrders([...demo, ...orders])
}

/** 按用户及可选状态过滤本地订单，保留存储顺序，不额外按时间排序。 */
export async function dbListOrders(userId: string, status?: OrderStatus | 'ALL') {
  await delay(180)
  let list = allOrders().filter((o) => o.userId === userId)
  if (status && status !== 'ALL') list = list.filter((o) => o.status === status)
  return list
}

export async function dbGetOrder(userId: string, orderId: string) {
  await delay(150)
  const order = allOrders().find((o) => o.id === orderId && o.userId === userId)
  if (!order) return null
  return order
}
