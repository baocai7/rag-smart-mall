import { demoProductDetails } from '@/mocks/demo-data'
import type {
  Address,
  CartLine,
  CheckoutPreview,
  CreateOrderPayload,
  Order,
  OrderItem,
  OrderStatus,
} from '@/types/commerce'
import { delay } from '@/api/http'

const CART_KEY = 'zg_cart_v1'
const GUEST_CART_KEY = 'zg_guest_cart_v1'
const ADDR_KEY = 'zg_addr_v1'
const ORDER_KEY = 'zg_orders_v1'
const PREVIEW_KEY = 'zg_preview_v1'

type PreviewRecord = CheckoutPreview & {
  userId: string
  addressId?: string
  expiresAt: number
}

function uid(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`
}

function money(n: number) {
  return n.toFixed(2)
}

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

function ensureSeedAddresses(userId: string): Address[] {
  const key = addrKey(userId)
  let list = read<Address[]>(key, [])
  if (!list.length) {
    list = [
      {
        id: uid('addr'),
        receiver: '张同学',
        phone: '13800138000',
        province: '上海市',
        city: '上海市',
        district: '浦东新区',
        detail: '张江路 88 号 智购演示园区 A座',
        isDefault: true,
      },
    ]
    write(key, list)
  }
  return list
}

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

export async function dbAddCart(
  userId: string | null,
  payload: { productId: string; skuId: string; quantity: number },
) {
  await delay(200)
  const product = demoProductDetails.find((p) => p.id === payload.productId && p.onSale)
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
      id: uid('cart'),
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
  lineId: string,
  patch: { quantity?: number; selected?: boolean },
) {
  await delay(120)
  const lines = getCart(userId)
  const line = lines.find((l) => l.id === lineId)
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
    .filter((l) => l.id !== lineId)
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

export async function dbMergeGuestCart(userId: string) {
  await delay(100)
  const guest = getCart(null)
  if (!guest.length) return getCart(userId)
  const userLines = getCart(userId)
  for (const g of guest) {
    const hit = userLines.find((u) => u.skuId === g.skuId)
    if (hit) hit.quantity = Math.min(99, hit.quantity + g.quantity)
    else userLines.push({ ...g, id: uid('cart') })
  }
  saveCart(userId, userLines.map(revalidateLine))
  saveCart(null, [])
  return getCart(userId)
}

export async function dbListAddresses(userId: string) {
  await delay(120)
  return ensureSeedAddresses(userId)
}

export async function dbSaveAddress(userId: string, input: Omit<Address, 'id'> & { id?: string }) {
  await delay(160)
  const list = ensureSeedAddresses(userId)
  if (input.isDefault) list.forEach((a) => (a.isDefault = false))
  if (input.id) {
    const idx = list.findIndex((a) => a.id === input.id)
    if (idx >= 0) list[idx] = { ...list[idx], ...input, id: input.id }
  } else {
    list.push({
      id: uid('addr'),
      receiver: input.receiver,
      phone: input.phone,
      province: input.province,
      city: input.city,
      district: input.district,
      detail: input.detail,
      isDefault: input.isDefault,
    })
  }
  if (!list.some((a) => a.isDefault) && list[0]) list[0].isDefault = true
  write(addrKey(userId), list)
  return list
}

export async function dbDeleteAddress(userId: string, id: string) {
  await delay(120)
  let list = ensureSeedAddresses(userId).filter((a) => a.id !== id)
  if (list.length && !list.some((a) => a.isDefault)) list[0].isDefault = true
  write(addrKey(userId), list)
  return list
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

export async function dbPreviewCheckout(userId: string): Promise<CheckoutPreview> {
  await delay(220)
  const selected = getCart(userId).filter((l) => l.selected)
  if (!selected.length) throw new Error('请先勾选要结算的商品')

  const invalidLines = selected
    .filter((l) => l.issue)
    .map((l) => ({ cartLineId: l.id, message: l.issueMessage || '不可结算' }))

  const valid = selected.filter((l) => !l.issue).map(revalidateLine)
  const stillInvalid = valid.filter((l) => l.issue)
  for (const l of stillInvalid) {
    invalidLines.push({ cartLineId: l.id, message: l.issueMessage || '不可结算' })
  }

  const okItems = valid.filter((l) => !l.issue).map(lineToOrderItem)
  const goodsAmount = money(okItems.reduce((s, i) => s + Number(i.amount), 0))
  const freightAmount = '0.00'
  const preview: PreviewRecord = {
    previewToken: uid('prev'),
    userId,
    goodsAmount,
    freightAmount,
    payAmount: goodsAmount,
    items: okItems,
    invalidLines,
    expiresAt: Date.now() + 10 * 60 * 1000,
  }
  const map = read<Record<string, PreviewRecord>>(PREVIEW_KEY, {})
  map[preview.previewToken] = preview
  write(PREVIEW_KEY, map)
  return preview
}

function allOrders(): Order[] {
  return read<Order[]>(ORDER_KEY, [])
}

function saveOrders(orders: Order[]) {
  write(ORDER_KEY, orders)
}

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

  // Re-check stock at create time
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
    addressSnapshot: {
      receiver: address.receiver,
      phone: address.phone,
      province: address.province,
      city: address.city,
      district: address.district,
      detail: address.detail,
    },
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

  // Reduce mock stock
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
  type: 'REFUND_ONLY' | 'REFUND_RETURN' | 'EXCHANGE'
  reason: string
  description: string
  skuIds: string[]
}

export type AfterSaleResult = {
  ticketNo: string
  order: Order
}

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
  const typeLabel =
    input.type === 'REFUND_ONLY' ? '仅退款' : input.type === 'EXCHANGE' ? '换货' : '退货退款'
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

/** Seed demo PAID/PICKING orders for admin fulfillment when queue empty. */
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
