/**
 * 管理端 —— 人工客服队列与会话接管接口模块。
 *
 * 提供人工客服队列查询、坐席统计、会话详情获取、接管工单、发送人工回复、
 * 结束接管并归档等请求；多个失败分支会回退到本模块内存中的演示状态。
 * 回退没有按环境开关隔离，不能把返回成功当作服务端已接管、回复或归档的凭据。
 */

import apiClient from './apiClient'
import { ADMIN_CS_ENDPOINTS, type AdminCsQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 工单优先级：高 / 中 / 低 */
export type TicketPriority = 'HIGH' | 'MEDIUM' | 'LOW'
/** 工单处理状态：排队等待 / 人工处理中 / 已解决 */
export type TicketStatus = 'WAITING' | 'IN_PROGRESS' | 'RESOLVED'
/** 触发人工接管的原因类型 */
export type TicketTriggerReason = 'NEGATIVE_FEEDBACK' | 'LOW_CONFIDENCE' | 'USER_REQUEST'

/**
 * 人工客服咨询工单条目。
 */
export interface ConsultTicket {
  /** 工单短 ID（如 C-8821） */
  id: string
  /** 关联 AI 会话流水号 */
  sessionNo: string
  /** 工单优先级 */
  priority: TicketPriority
  /** 咨询来源渠道 */
  channel: string
  /** 脱敏后的咨询摘要 */
  maskedSummary: string
  /** 用户已等待时长描述 */
  waitTime: string
  /** 触发人工接管原因枚举 */
  triggerReason: TicketTriggerReason
  /** 触发原因中文展示文案 */
  triggerReasonLabel: string
  /** 当前工单状态 */
  status: TicketStatus
  /** 当前接管坐席名称，未接管时为 null */
  assignee: string | null
  /** 关联商品名称 */
  associatedProduct?: string
  /** 关联订单号 */
  associatedOrderId?: string
  /** AI 回答置信度分数 */
  confidenceScore?: number
  /** 工单创建时间（ISO 字符串） */
  createdAt: string
}

/**
 * 客服会话时间线中的单条消息。
 */
export interface CsMessage {
  /** 消息 ID */
  id: string
  /** 发送方角色（买家 / 智能助手 / 人工客服 / 系统通知） */
  role: 'USER' | 'ASSISTANT' | 'AGENT' | 'SYSTEM'
  /** 发送者展示名称 */
  senderName: string
  /** 消息正文内容 */
  content: string
  /** 格式化时间字符串 */
  time: string
  /** 是否收到负面反馈（点踩） */
  negativeFeedback?: boolean
  /** 负面反馈说明 */
  negativeFeedbackReason?: string
  /** AI 置信度评分 */
  confidenceScore?: number
  /** 引用的知识库片段摘要 */
  citationExcerpt?: string
}

/**
 * 客服接管工作台详情数据。
 */
export interface TakeoverTicketDetail {
  /** 当前工单基本信息 */
  ticket: ConsultTicket
  /** 完整会话历史消息列表 */
  messages: CsMessage[]
  /** AI 为坐席提供的辅助参考建议 */
  aiSuggestion: {
    /** 建议参考摘录 */
    excerpt: string
    /** 知识来源文档名称 */
    source: string
    /** 来源页码 */
    page?: number
    /** 建议置信度 */
    confidence: number
  }
}

/**
 * 人工客服排队与处理效能全局统计指标。
 */
export interface CsStats {
  /** 今日人工接管总数 */
  todayTakeoverCount: number
  /** 平均响应时长（秒） */
  avgResponseSeconds: number
  /** AI 独立解决率（百分比） */
  aiResolutionRate: number
  /** 当前排队等待长度 */
  queueLength: number
  /** 高优先级待处理工单数 */
  highPriorityCount: number
}

// 原型演示用合成工单；商品、订单、时间与置信度不代表实时业务记录。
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

// 当前模块实例内共享的演示状态；不是跨标签页、跨坐席或服务端持久化状态。
let stateTickets: ConsultTicket[] = JSON.parse(JSON.stringify(INITIAL_TICKETS))
let stateMessages: Record<string, CsMessage[]> = JSON.parse(JSON.stringify(INITIAL_MESSAGES_MAP))
let activeTicketId: string | null = 'C-8821' // 默认持有 #C-8821 工单以完全吻合原型 takeover.html

// 初始化接管状态
const c8821 = stateTickets.find(t => t.id === 'C-8821')
if (c8821) {
  c8821.status = 'IN_PROGRESS'
  c8821.assignee = '客服-小周'
}

/**
 * 后端人工客服会话列表接口返回的原始条目结构。
 */
export interface BackendCsConversation {
  /** 会话流水号 */
  sessionNo: string
  /** 会话状态 */
  status: string
  /** AI 是否已暂停（处于人工接管中） */
  aiPaused: boolean
  /** 最后消息时间 */
  lastMessageAt: string
  /** 识别到的用户意图 */
  intent: string
  /** 追踪状态 */
  traceStatus?: string
  /** 用户满意度评价 */
  satisfaction: string
  /** 是否命中知识库 */
  knowledgeHit?: boolean | null
  /** 工具调用是否失败 */
  toolFailed?: boolean | null
  /** 脱敏摘要 */
  maskedSummary?: string
}

/**
 * 将后端返回的客服会话 DTO 映射为前端工作台展示用的工单结构。
 *
 * 优先级与触发原因由字段推导；等待时长、坐席、商品、订单及置信度含固定演示值。
 * 此映射不能证明这些展示字段已由服务端提供。
 *
 * @param item 后端客服会话条目
 * @returns 标准化的前端咨询工单对象
 */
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

/**
 * 管理端人工客服与接管接口集合。
 */
export const adminCsApi = {
  /**
   * 获取人工客服咨询队列列表，支持按优先级、状态、触发原因与关键词筛选；
   * 请求失败、结构不符合条件或真实 items 为空时，都会回退至本地模拟工单列表。
   * 额外筛选只作用于当前返回页，total 仍优先使用后端值，可能不同于筛后条数。
   *
   * @param query 队列筛选参数
   * @returns 过滤后的工单列表及总数
   */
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
      // 任意请求异常均进入本地演示回退，不能据此判定接口一定未开放。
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

  /** 获取统计；失败时今日接管数、响应时长和解决率为预设值，仅队列数按本地状态计算。 */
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

  /** 返回本模块记录的活动工单 ID，不向服务端核实当前坐席占用。 */
  getActiveTicketId(): string | null {
    return activeTicketId
  },

  /** 查询详情；失败时可为未知 ID 合成工单、消息与参考建议，不能作为真实历史。 */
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
   * 本地仅阻止接管与 activeTicketId 不同的工单，抛普通 Error（不是 HTTP 409）。
   * 请求异常也可能转为演示成功；此检查不提供服务端坐席互斥能力。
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
      // 除消息包含“接管冲突”的 Error 外，其他异常均转换为本地状态变迁。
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

  /** 非空回复先提交接口；失败时仅追加到本地演示消息，未证明对端收到。 */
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

  /** 请求结束接管；失败时只修改本地工单并追加演示通知，不能据此确认服务端已恢复 AI。 */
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
