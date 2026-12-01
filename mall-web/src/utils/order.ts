import { ORDER_STATUS_LABEL, type Order, type OrderStatus } from '@/types/commerce'
import { formatDateTime, formatShortDateTime } from '@/utils/datetime'

export const ORDER_TABS = [
  { key: 'ALL', label: '全部' },
  { key: 'PENDING_PAYMENT', label: '待支付' },
  { key: 'PAID', label: '待发货' },
  { key: 'SHIPPED', label: '待收货' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'AFTER_SALE', label: '退款 / 售后' },
] as const

export type OrderTab = (typeof ORDER_TABS)[number]['key']

const TAB_KEYS = ORDER_TABS.map((tab) => tab.key)

export function parseOrderTab(value: unknown): OrderTab {
  return typeof value === 'string' && TAB_KEYS.includes(value as OrderTab) ? (value as OrderTab) : 'ALL'
}

export function matchesOrderTab(order: Order, tab: OrderTab) {
  if (tab === 'ALL') return true
  if (tab === 'PAID') return order.status === 'PAID' || order.status === 'PICKING'
  return order.status === tab
}

/** 按创建时间与固定 30 分钟估算剩余分钟，依赖客户端时钟；不读取服务端配置或推进订单关闭。 */
export function remainingPayMinutes(order: Order) {
  const remain = 30 * 60 * 1000 - (Date.now() - new Date(order.createdAt).getTime())
  return Math.max(0, Math.ceil(remain / 60_000))
}

export function orderItemCount(order: Order) {
  return order.items.reduce((sum, item) => sum + item.quantity, 0)
}

export function orderTitle(order: Order) {
  const first = order.items[0]
  if (!first) return '订单商品'
  if (order.items.length === 1) return first.title
  return `${first.title}等 ${orderItemCount(order)} 件商品`
}

export function orderSpecs(order: Order) {
  if (order.items.length === 1) {
    return `${order.items[0]?.specsText || ''} × ${order.items[0]?.quantity || 0}`
  }
  return order.items.map((item) => item.specsText).filter(Boolean).join('、')
}

export function orderStateLabel(order: Order) {
  if (order.status === 'PAID' || order.status === 'PICKING') return '待发货'
  if (order.status === 'SHIPPED') return '运输中'
  if (order.status === 'PENDING_PAYMENT') return '等待付款'
  return ORDER_STATUS_LABEL[order.status]
}

/** 生成状态提示，含预计送达/售后时效等固定兜底文案；这些不是接口给出的时效保证。 */
export function orderStateHint(order: Order) {
  if (order.status === 'PENDING_PAYMENT') return '超时后自动关闭'
  if (order.status === 'PAID' || order.status === 'PICKING') return '仓库正在备货'
  if (order.status === 'SHIPPED') return order.shipment?.events[0]?.label || '预计即将送达'
  if (order.status === 'COMPLETED') {
    const done = order.timeline.find((event) => event.status === 'COMPLETED')
    return done ? `${formatDateTime(done.at).slice(0, 10)} 签收` : '交易完成'
  }
  if (order.status === 'AFTER_SALE') return '预计 1 个工作日完成'
  if (order.status === 'CANCELLED') return '库存已释放'
  return '以服务端状态为准'
}

/** 从售后时间线解析服务单号（如 AS20260901-1024），无则空串。 */
export function afterSaleTicket(order: Order) {
  const event = [...order.timeline].reverse().find((item) => item.status === 'AFTER_SALE')
  return event?.label.match(/AS\d{8}-\d{4}/)?.[0] || ''
}

/** 从售后时间线解析处理方式文案（仅退款 / 换货 / 退货退款）。 */
export function afterSaleTypeLabel(order: Order) {
  const event = [...order.timeline].reverse().find((item) => item.status === 'AFTER_SALE')
  return event?.label.match(/（(仅退款|换货|退货退款)/)?.[1] || ''
}

export function orderHeadExtra(order: Order) {
  if (order.status === 'PENDING_PAYMENT') {
    const minutes = remainingPayMinutes(order)
    return minutes > 0 ? `剩余 ${minutes} 分钟` : '即将关闭'
  }
  if (order.status === 'SHIPPED' && order.shipment) {
    return `${order.shipment.company} ${order.shipment.trackingNo}`
  }
  if (order.status === 'COMPLETED') return '交易完成'
  if (order.status === 'AFTER_SALE') {
    const ticket = afterSaleTicket(order)
    return ticket ? `服务单 ${ticket}` : '售后处理中'
  }
  if (order.status === 'CANCELLED') return '已关闭'
  return ''
}

/** 订单头部的静态状态说明；这里只选择文案，不执行支付、防重扣、库存释放或通知。 */
export function orderHeroCopy(order: Order) {
  switch (order.status) {
    case 'PENDING_PAYMENT':
      return {
        label: '待支付',
        title: '请尽快完成支付',
        description: '订单保留 30 分钟。超时后将关闭并释放库存，期间可重新支付，不会重复扣款。',
      }
    case 'PAID':
    case 'PICKING':
      return {
        label: '待发货',
        title: '仓库正在备货',
        description: '付款成功后仓库开始拣货，发货后你会收到物流通知。',
      }
    case 'SHIPPED':
      return {
        label: '待收货',
        title: order.shipment?.events[0]?.label || '包裹正在运输中',
        description: '配送前快递员将联系你。确认收货后订单完成。',
      }
    case 'COMPLETED':
      return {
        label: '已完成',
        title: '交易已完成',
        description: '感谢购买。如需退换，可在售后时效内申请。',
      }
    case 'CANCELLED':
      return {
        label: '已取消',
        title: '订单已关闭',
        description: '该订单已取消，库存已释放，无法继续支付。',
      }
    case 'AFTER_SALE':
      return {
        label: '售后中',
        title: '售后审核中',
        description: '售后申请已提交，预计 1 个工作日完成审核。',
      }
  }
}

/** 由三个已展示金额计算折扣差值，仅供展示，浮点计算结果不作为服务端结算凭证。 */
export function orderDiscount(order: Order) {
  const discount = Number(order.goodsAmount) + Number(order.freightAmount) - Number(order.payAmount)
  return Number.isFinite(discount) && discount > 0 ? discount.toFixed(2) : '0.00'
}

export function timelineAt(order: Order, status: string) {
  const event = [...order.timeline].reverse().find((item) => item.status === status)
  return event?.at
}

/** 出库/运输时间：优先订单状态时间线 SHIPPED，否则取物流事件首条（Day30B 倒序最新）。 */
export function shippedAt(order: Order) {
  return timelineAt(order, 'SHIPPED') || order.shipment?.events[0]?.at
}

/** 按订单状态推导页面步骤；运输与出库共用可用发货时间，没有逐个阶段的真实事件则不另行补造。 */
export function progressSteps(order: Order) {
  const created = formatShortDateTime(order.createdAt)
  const paid = formatShortDateTime(order.paidAt || timelineAt(order, 'PAID'))
  const shipped = formatShortDateTime(shippedAt(order))
  const completed = formatShortDateTime(timelineAt(order, 'COMPLETED'))
  const status: OrderStatus = order.status
  const rank: Record<OrderStatus, number> = {
    PENDING_PAYMENT: 1,
    PAID: 2,
    PICKING: 2,
    SHIPPED: 3,
    COMPLETED: 5,
    CANCELLED: 0,
    AFTER_SALE: 0,
  }
  const current = rank[status]
  const stateOf = (index: number) => {
    if (current <= 0) return ''
    if (index < current) return 'done'
    if (index === current) return 'current'
    return ''
  }
  return [
    { title: '提交订单', time: created || '已提交', state: current > 0 ? 'done' : '' },
    { title: '付款成功', time: paid || (current === 1 ? '等待付款' : ''), state: stateOf(1) },
    { title: '商品出库', time: shipped || (current === 2 ? '拣货中' : ''), state: stateOf(2) },
    { title: '运输中', time: shipped || (current === 3 ? '配送中' : ''), state: stateOf(3) },
    { title: '完成', time: completed || (current >= 5 ? '已签收' : '等待签收'), state: stateOf(4) },
  ]
}
