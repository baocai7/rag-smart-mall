import { listOrders, getOrder } from '@/api/domains/order/order.api'
import type { ToolResult } from '@/types/assistant'
import { ORDER_STATUS_LABEL, type Order } from '@/types/commerce'
import { formatDateTime, formatShortDateTime } from '@/utils/datetime'

/**
 * C11 物流意图的诚实事实路径：真实订单旁路下读 GET /orders，不宣称 MCP/RAG。
 * 搜索 / SSE / estimateDelivery 仍未开放时，仅此旁路可用。
 */

export function isOrderLogisticsQuestion(question: string): boolean {
  const q = question.trim()
  if (!q) return false
  if (/售后单|AS\d{8}-\d{4}/.test(q) && !/物流|到哪|包裹|运单|快递/.test(q)) return false
  return (
    /物流|到哪|包裹|运单|快递/.test(q) ||
    /订单\s*[A-Za-z0-9_-]{4,}/.test(q) ||
    /我的订单|我的包裹/.test(q)
  )
}

/** 从问句里抽订单号提示；无则返回空，由调用方回退到最近订单。 */
export function extractOrderNoHint(question: string): string {
  const labeled = question.match(/订单\s*([A-Za-z0-9_-]{4,})/)
  if (labeled?.[1]) return labeled[1]
  const zg = question.match(/\b(ZG\d{6,})\b/i)
  if (zg?.[1]) return zg[1]
  return ''
}

export type OrderLogisticsFact = {
  text: string
  toolResult: ToolResult
  orderId: string
  orderNo: string
}

export function buildOrderLogisticsFact(order: Order): OrderLogisticsFact {
  const statusLabel = ORDER_STATUS_LABEL[order.status] || order.status
  const shipment = order.shipment
  const latest = shipment?.events[0]
  const lines = [
    `订单 ${order.orderNo} 当前状态：${statusLabel}。`,
    '以下为本人订单详情接口返回的事实（非 MCP、非 RAG 生成）。',
  ]

  if (shipment) {
    lines.push(`物流：${shipment.company} ${shipment.trackingNo}。`)
    if (latest) {
      lines.push(
        `最新节点：${formatShortDateTime(latest.at)} ${latest.label}${latest.status ? `（${latest.status}）` : ''}。`,
      )
    } else {
      lines.push('运单已生成，暂无消费者可见物流节点；可稍后在订单详情刷新。')
    }
  } else if (order.status === 'PAID' || order.status === 'PICKING') {
    lines.push('仓库尚未发货或尚无可视物流事件；发货后订单详情会出现承运商与运单。')
  } else if (order.status === 'PENDING_PAYMENT') {
    lines.push('订单仍待支付，暂无物流信息。')
  } else if (order.status === 'CANCELLED') {
    lines.push('订单已取消，无物流轨迹。')
  } else {
    lines.push('当前没有可展示的物流时间线。')
  }

  const fields = [
    { label: '订单', value: order.orderNo },
    { label: '状态', value: statusLabel },
  ]
  if (shipment) {
    fields.push({ label: '物流', value: `${shipment.company} ${shipment.trackingNo}` })
    if (latest) {
      fields.push({ label: '轨迹', value: `${formatDateTime(latest.at)} ${latest.label}` })
    }
  }

  return {
    text: lines.join('\n'),
    toolResult: {
      toolName: 'get_order_detail',
      source: '订单详情 API · GET /orders/{id}',
      timestamp: new Date().toISOString(),
      fields,
    },
    orderId: order.id,
    orderNo: order.orderNo,
  }
}

/** 只在 listOrders 返回的当前列表内匹配订单号；无提示时取首条，详情为空时用列表摘要，不补造物流事件。 */
export async function resolveOrderLogisticsFact(
  question: string,
  signal?: AbortSignal,
): Promise<OrderLogisticsFact | { error: string }> {
  const hint = extractOrderNoHint(question)
  const orders = await listOrders('ALL', signal)
  if (!orders.length) {
    return { error: '当前账号还没有订单。请先下单并支付后，再查询物流。' }
  }

  const summary = hint
    ? orders.find((item) => item.orderNo === hint || item.orderNo.includes(hint) || item.id === hint)
    : orders[0]

  if (hint && !summary) {
    return {
      error: `未找到订单号「${hint}」对应的本人订单。请核对订单号，或到「我的订单」打开详情。`,
    }
  }
  if (!summary) {
    return { error: '无法确定要查询的订单。' }
  }

  const detail = (await getOrder(summary.id, signal)) || summary
  return buildOrderLogisticsFact(detail)
}
