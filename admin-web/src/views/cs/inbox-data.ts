/**
 * B14 咨询队列领域契约与原型基线数据
 * 对照原型 mall-ui-prototype/admin/inbox.html
 */
import type { TicketPriority, TicketStatus, ConsultTicket, CsStats } from '@/api/admin-cs'

export interface PriorityTagMeta {
  label: string
  tagClass: string
  buttonClass: string
}

export const DEMO_CS_STATS: CsStats = {
  todayTakeoverCount: 14,
  avgResponseSeconds: 42,
  aiResolutionRate: 89.4,
  queueLength: 3,
  highPriorityCount: 1,
}

export const DEMO_INBOX_TICKETS: ConsultTicket[] = [
  {
    id: 'C-8821',
    sessionNo: 'SESS-20261021-08821',
    priority: 'HIGH',
    channel: '商品详情页抽屉',
    maskedSummary: '「耳机连不上电脑，已经重启三次了！！」（情绪激烈）',
    waitTime: '6 分钟',
    triggerReason: 'NEGATIVE_FEEDBACK',
    triggerReasonLabel: '用户连续 2 次点踩',
    status: 'WAITING',
    assignee: null,
    associatedProduct: '智听 Pro 降噪耳机',
    associatedOrderId: 'ZG2026090100004',
    confidenceScore: 0.42,
    createdAt: new Date(Date.now() - 6 * 60 * 1000).toISOString(),
  },
  {
    id: 'C-8817',
    sessionNo: 'SESS-20261021-08817',
    priority: 'MEDIUM',
    channel: 'AI 助手全页',
    maskedSummary: '「订单退款多久到账」——AI 置信度 0.42，建议人工确认',
    waitTime: '12 分钟',
    triggerReason: 'LOW_CONFIDENCE',
    triggerReasonLabel: '低置信度（<0.5）',
    status: 'WAITING',
    assignee: null,
    associatedProduct: '极简机械键盘 K87',
    associatedOrderId: 'ZG2026083000012',
    confidenceScore: 0.42,
    createdAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
  },
  {
    id: 'C-8812',
    sessionNo: 'SESS-20261021-08812',
    priority: 'LOW',
    channel: '订单详情',
    maskedSummary: '「发票抬头可以改吗」',
    waitTime: '28 分钟',
    triggerReason: 'USER_REQUEST',
    triggerReasonLabel: '用户主动请求人工',
    status: 'WAITING',
    assignee: null,
    associatedProduct: undefined,
    associatedOrderId: 'ZG2026082900088',
    createdAt: new Date(Date.now() - 28 * 60 * 1000).toISOString(),
  },
]

/**
 * 格式化工单优先级标签与按钮风格
 */
export function formatTicketPriorityTag(priority: TicketPriority): PriorityTagMeta {
  switch (priority) {
    case 'HIGH':
      return { label: '高', tagClass: 'tag--red', buttonClass: 'btn--cta' }
    case 'MEDIUM':
      return { label: '中', tagClass: 'tag--amber', buttonClass: 'btn--primary' }
    case 'LOW':
    default:
      return { label: '低', tagClass: 'tag--gray', buttonClass: 'btn--primary' }
  }
}

/**
 * 格式化工单状态标签
 */
export function formatTicketStatusTag(status: TicketStatus): { label: string; tagClass: string } {
  switch (status) {
    case 'IN_PROGRESS':
      return { label: '处理中', tagClass: 'tag--amber' }
    case 'RESOLVED':
      return { label: '已办结', tagClass: 'tag--green' }
    case 'WAITING':
    default:
      return { label: '待接管', tagClass: 'tag--blue' }
  }
}

/**
 * 客服坐席 0/1 独占工单接管规则校验
 * 每个坐席同一时间只允许一个活动工单（0/1 约束）
 */
export function canTakeoverTicket(
  activeTicketId: string | null,
  targetTicketId: string,
): { allowed: boolean; reason?: string } {
  if (!activeTicketId) {
    return { allowed: true }
  }
  if (activeTicketId === targetTicketId) {
    return { allowed: true, reason: '当前正在处理该工单' }
  }
  return {
    allowed: false,
    reason: `坐席当前已有活动工单 #${activeTicketId}，需先办结或交还 AI 托管后方可接管新工单（0/1 约束）`,
  }
}
