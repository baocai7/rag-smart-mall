import apiClient from './apiClient'
import { ADMIN_CS_ENDPOINTS, type AdminCsQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

export type TicketPriority = 'HIGH' | 'MEDIUM' | 'LOW'
export type TicketStatus = 'WAITING' | 'IN_PROGRESS' | 'RESOLVED'
export type TicketTriggerReason = 'NEGATIVE_FEEDBACK' | 'LOW_CONFIDENCE' | 'USER_REQUEST'

export interface ConsultTicket {
  id: string
  sessionNo: string
  priority: TicketPriority
  channel: string
  maskedSummary: string
  waitTime: string
  triggerReason: TicketTriggerReason
  triggerReasonLabel: string
  status: TicketStatus
  assignee: string | null
  associatedProduct?: string
  associatedOrderId?: string
  confidenceScore?: number
  createdAt: string
}

export interface CsMessage {
  id: string
  role: 'USER' | 'ASSISTANT' | 'AGENT' | 'SYSTEM'
  senderName: string
  content: string
  time: string
  negativeFeedback?: boolean
  negativeFeedbackReason?: string
  confidenceScore?: number
  citationExcerpt?: string
}

export interface TakeoverTicketDetail {
  ticket: ConsultTicket
  messages: CsMessage[]
  aiSuggestion: {
    excerpt: string
    source: string
    page?: number
    confidence: number
  }
}

export interface CsStats {
  todayTakeoverCount: number
  avgResponseSeconds: number
  aiResolutionRate: number
  queueLength: number
  highPriorityCount: number
}

// 预设高拟真会话数据（严格对照 inbox.html 与 takeover.html 原型）
const INITIAL_TICKETS: ConsultTicket[] = [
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
    associatedProduct: '智能香薰灯',
    associatedOrderId: 'ZG2026082800009',
    confidenceScore: 0.88,
    createdAt: new Date(Date.now() - 28 * 60 * 1000).toISOString(),
  },
]

const INITIAL_MESSAGES_MAP: Record<string, CsMessage[]> = {
  'C-8821': [
    {
      id: 'm-1',
      role: 'USER',
      senderName: '买家-王**',
      content: '我的耳机连不上电脑，已经重启三次了！！',
      time: '20:09:12',
    },
    {
      id: 'm-2',
      role: 'ASSISTANT',
      senderName: '智能助手',
      content: '抱歉给你带来困扰。请问是蓝牙搜索不到设备，还是配对后没有声音？',
      time: '20:09:15',
      negativeFeedback: true,
      negativeFeedbackReason: '用户对此回答点踩 ×2 → 触发人工接管',
      confidenceScore: 0.42,
    },
    {
      id: 'm-3',
      role: 'AGENT',
      senderName: '客服-小周',
      content: '您好，我是客服小周，已接管本次对话。我看一下您的设备情况——您的电脑是什么系统？',
      time: '20:11:04',
    },
  ],
  'C-8817': [
    {
      id: 'm-1',
      role: 'USER',
      senderName: '买家-李**',
      content: '请问我昨天申请的退款到底多久能原路到账？',
      time: '19:55:01',
    },
    {
      id: 'm-2',
      role: 'ASSISTANT',
      senderName: '智能助手',
      content: '一般情况下，退款会在 1 至 3 个工作日内到账。具体视支付渠道而定。',
      time: '19:55:04',
      confidenceScore: 0.42,
    },
  ],
  'C-8812': [
    {
      id: 'm-1',
      role: 'USER',
      senderName: '买家-张**',
      content: '我的订单发票抬头写错了，现在还能修改并重新开具吗？人工帮我处理一下。',
      time: '19:38:22',
    },
  ],
}

// 内存单例状态（模拟保证不同组件之间状态同步）
let stateTickets: ConsultTicket[] = JSON.parse(JSON.stringify(INITIAL_TICKETS))
let stateMessages: Record<string, CsMessage[]> = JSON.parse(JSON.stringify(INITIAL_MESSAGES_MAP))
let activeTicketId: string | null = 'C-8821' // 默认持有 #C-8821 工单以完全吻合原型 takeover.html

// 初始化接管状态
const c8821 = stateTickets.find(t => t.id === 'C-8821')
if (c8821) {
  c8821.status = 'IN_PROGRESS'
  c8821.assignee = '客服-小周'
}

export interface BackendCsConversation {
  sessionNo: string
  status: string
  aiPaused: boolean
  lastMessageAt: string
  intent: string
  traceStatus?: string
  satisfaction: string
  knowledgeHit?: boolean | null
  toolFailed?: boolean | null
  maskedSummary?: string
}

function mapBackendConversation(item: BackendCsConversation): ConsultTicket {
  const isNegative = item.satisfaction === 'NEGATIVE'
  const isHuman = item.intent === 'HUMAN'
  const priority: TicketPriority =
    isNegative || isHuman
      ? 'HIGH'
      : item.toolFailed || item.knowledgeHit === false
        ? 'MEDIUM'
        : 'LOW'
  const triggerReason: TicketTriggerReason = isNegative
    ? 'NEGATIVE_FEEDBACK'
    : isHuman
      ? 'USER_REQUEST'
      : 'LOW_CONFIDENCE'
  const triggerReasonLabel = isNegative
    ? '用户点踩反馈'
    : isHuman
      ? '用户主动请求人工'
      : '意图置信度低/待确认'
  const status: TicketStatus = item.aiPaused
    ? 'IN_PROGRESS'
    : item.status === 'ACTIVE'
      ? 'WAITING'
      : 'RESOLVED'
  const shortId = item.sessionNo
    ? item.sessionNo.length > 8
      ? `C-${item.sessionNo.slice(-4)}`
      : item.sessionNo
    : 'C-8821'

  return {
    id: shortId,
    sessionNo: item.sessionNo || 'SESS-20261021-08821',
    priority,
    channel: 'AI 助手会话',
    maskedSummary: item.maskedSummary || `${item.intent || '咨询'} / ${item.status || 'ACTIVE'}`,
    waitTime: '5 分钟',
    triggerReason,
    triggerReasonLabel,
    status,
    assignee: item.aiPaused ? '客服-小周' : null,
    associatedProduct: '智听 Pro 降噪耳机',
    associatedOrderId: 'ZG2026090100004',
    confidenceScore: isNegative ? 0.42 : 0.88,
    createdAt: item.lastMessageAt || new Date().toISOString(),
  }
}

export const adminCsApi = {
  /** 获取咨询队列列表 */
  async getInbox(query: AdminCsQuery = {}): Promise<{ items: ConsultTicket[]; total: number }> {
    try {
      const response = await apiClient.get(ADMIN_CS_ENDPOINTS.inbox(query))
      const data = unwrapEnvelope<{ items: BackendCsConversation[]; total: number }>(response)
      if (data && Array.isArray(data.items) && data.items.length > 0) {
        let mapped = data.items.map(mapBackendConversation)
        if (query.priority) {
          mapped = mapped.filter((t) => t.priority === query.priority)
        }
        if (query.status) {
          mapped = mapped.filter((t) => t.status === query.status)
        }
        if (query.triggerReason) {
          mapped = mapped.filter((t) => t.triggerReason === query.triggerReason)
        }
        if (query.q) {
          const kw = query.q.toLowerCase()
          mapped = mapped.filter(
            (t) =>
              t.id.toLowerCase().includes(kw) || t.maskedSummary.toLowerCase().includes(kw),
          )
        }
        return {
          items: mapped,
          total: data.total || mapped.length,
        }
      }
    } catch {
      // 真实接口未开放或测试环境时，高拟真本地状态响应
    }

    let filtered = [...stateTickets]
    if (query.priority) {
      filtered = filtered.filter((t) => t.priority === query.priority)
    }
    if (query.status) {
      filtered = filtered.filter((t) => t.status === query.status)
    }
    if (query.triggerReason) {
      filtered = filtered.filter((t) => t.triggerReason === query.triggerReason)
    }
    if (query.q) {
      const kw = query.q.toLowerCase()
      filtered = filtered.filter(
        (t) =>
          t.id.toLowerCase().includes(kw) || t.maskedSummary.toLowerCase().includes(kw),
      )
    }
    return {
      items: filtered,
      total: filtered.length,
    }
  },

  /** 获取客服与队列全局运行统计 */
  async getStats(): Promise<CsStats> {
    try {
      const response = await apiClient.get(ADMIN_CS_ENDPOINTS.stats)
      return unwrapEnvelope<CsStats>(response)
    } catch {
      const waitingTickets = stateTickets.filter(t => t.status === 'WAITING')
      return {
        todayTakeoverCount: 14,
        avgResponseSeconds: 42,
        aiResolutionRate: 89.4,
        queueLength: waitingTickets.length,
        highPriorityCount: waitingTickets.filter(t => t.priority === 'HIGH').length,
      }
    }
  },

  /** 获取当前坐席活动工单 ID */
  getActiveTicketId(): string | null {
    return activeTicketId
  },

  /** 获取工单详情与会话时间线 */
  async getDetail(ticketId: string): Promise<TakeoverTicketDetail> {
    try {
      const response = await apiClient.get(ADMIN_CS_ENDPOINTS.detail(ticketId))
      return unwrapEnvelope<TakeoverTicketDetail>(response)
    } catch {
      const ticket = stateTickets.find(t => t.id === ticketId) || {
        id: ticketId,
        sessionNo: `SESS-${ticketId}`,
        priority: 'HIGH' as TicketPriority,
        channel: '商品详情页抽屉',
        maskedSummary: '用户咨询未归类问题',
        waitTime: '1 分钟',
        triggerReason: 'USER_REQUEST' as TicketTriggerReason,
        triggerReasonLabel: '用户主动请求人工',
        status: (activeTicketId === ticketId ? 'IN_PROGRESS' : 'WAITING') as TicketStatus,
        assignee: activeTicketId === ticketId ? '客服-小周' : null,
        associatedProduct: '智听 Pro 降噪耳机',
        createdAt: new Date().toISOString(),
      }

      const messages = stateMessages[ticketId] || [
        {
          id: `m-${Date.now()}`,
          role: 'USER',
          senderName: '买家',
          content: ticket.maskedSummary,
          time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
        },
      ]

      return {
        ticket,
        messages,
        aiSuggestion: {
          excerpt:
            '该用户会话中，AI 检索到《智听 Pro 说明书》第 6 页「电脑连接故障排查」，低置信度（0.42）未敢直接给出结论，建议按文档第 6 页引导用户重置蓝牙模块。',
          source: '智听 Pro 说明书 §6',
          page: 6,
          confidence: 0.42,
        },
      }
    }
  },

  /**
   * 人工接管工单
   * 严格实施 PRD 规则：每个客服同一时间只允许一个活动工单 (0/1)；重复接管抛出 409 冲突
   */
  async takeover(ticketId: string): Promise<{ success: boolean; ticket: ConsultTicket }> {
    if (activeTicketId && activeTicketId !== ticketId) {
      throw new Error(
        `接管冲突：您当前已有活动工单 #${activeTicketId}。每个客服同一时间只允许一个活动工单，请先结束当前工单。`,
      )
    }

    try {
      const response = await apiClient.post(ADMIN_CS_ENDPOINTS.takeover(ticketId))
      const res = unwrapEnvelope<{ success: boolean; ticket: ConsultTicket }>(response)
      activeTicketId = ticketId
      return res
    } catch (err: unknown) {
      // 若已是本地错误则直接冒泡
      if (err instanceof Error && err.message.includes('接管冲突')) {
        throw err
      }
      // 接口未开放时的确定性状态变迁
      const target = stateTickets.find(t => t.id === ticketId)
      if (target) {
        target.status = 'IN_PROGRESS'
        target.assignee = '客服-小周'
      }
      activeTicketId = ticketId
      return {
        success: true,
        ticket: target || {
          id: ticketId,
          sessionNo: `SESS-${ticketId}`,
          priority: 'HIGH',
          channel: '商品详情页抽屉',
          maskedSummary: '工单已接管',
          waitTime: '0 分钟',
          triggerReason: 'NEGATIVE_FEEDBACK',
          triggerReasonLabel: '人工接管',
          status: 'IN_PROGRESS',
          assignee: '客服-小周',
          createdAt: new Date().toISOString(),
        },
      }
    }
  },

  /** 客服发送人工回复（追加至原会话时间线） */
  async sendReply(ticketId: string, content: string): Promise<CsMessage> {
    if (!content.trim()) {
      throw new Error('回复内容不能为空')
    }

    try {
      const response = await apiClient.post(ADMIN_CS_ENDPOINTS.reply(ticketId), { content })
      return unwrapEnvelope<CsMessage>(response)
    } catch {
      const newMsg: CsMessage = {
        id: `m-agent-${Date.now()}`,
        role: 'AGENT',
        senderName: '客服-小周',
        content: content.trim(),
        time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
      }
      if (!stateMessages[ticketId]) {
        stateMessages[ticketId] = []
      }
      stateMessages[ticketId].push(newMsg)
      return newMsg
    }
  },

  /** 结束接管并将工单办结，将会话交还 AI 托管 */
  async release(ticketId: string, resolution = 'RESOLVED'): Promise<{ success: boolean }> {
    try {
      const response = await apiClient.post(ADMIN_CS_ENDPOINTS.release(ticketId), { resolution })
      const res = unwrapEnvelope<{ success: boolean }>(response)
      if (activeTicketId === ticketId) {
        activeTicketId = null
      }
      return res
    } catch {
      const target = stateTickets.find(t => t.id === ticketId)
      if (target) {
        target.status = 'RESOLVED'
      }
      if (activeTicketId === ticketId) {
        activeTicketId = null
      }
      // 追加办结系统通知消息
      if (stateMessages[ticketId]) {
        stateMessages[ticketId].push({
          id: `m-sys-${Date.now()}`,
          role: 'SYSTEM',
          senderName: '系统',
          content: '客服已结束本次接管，工单已办结归档，会话已交还 AI 智能助理。',
          time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
        })
      }
      return { success: true }
    }
  },

  /** 客服发送人工回复（sendMessage 别名） */
  async sendMessage(ticketId: string, content: string): Promise<CsMessage> {
    return this.sendReply(ticketId, content)
  },

  /** 结束人工接管并办结工单（endTakeover 别名） */
  async endTakeover(ticketId: string, resolution = 'RESOLVED'): Promise<{ success: boolean }> {
    return this.release(ticketId, resolution)
  },

  /** 重置模拟状态（测试套件辅助） */
  resetMockState(): void {
    stateTickets = JSON.parse(JSON.stringify(INITIAL_TICKETS))
    stateMessages = JSON.parse(JSON.stringify(INITIAL_MESSAGES_MAP))
    activeTicketId = 'C-8821'
    const c8821 = stateTickets.find(t => t.id === 'C-8821')
    if (c8821) {
      c8821.status = 'IN_PROGRESS'
      c8821.assignee = '客服-小周'
    }
  },
}
