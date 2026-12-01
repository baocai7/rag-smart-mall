/** 客服咨询与 FAQ 的本地演示库，队列由预设摘要生成；发布后的索引完成由定时器模拟，不触发真实检索索引。 */
import type {
  ConsultQuery,
  ConsultTicket,
  FaqItem,
  FaqStatus,
} from '@/types/support'
import type { PageResult } from '@/types/catalog'
import { delay } from '@/api/http'

const STORAGE_KEY = 'zg_admin_support_v1'

type DbState = {
  tickets: ConsultTicket[]
  faqs: FaqItem[]
}

function uid(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`
}

function now() {
  return new Date().toISOString()
}

function seed(): DbState {
  const t = Date.now()
  const tickets: ConsultTicket[] = [
    {
      id: 'tkt_001',
      sessionId: 'sess_a1',
      userMask: '用户 138****8001',
      intent: 'PRODUCT',
      summary: '询问智听 Pro 能否同时连接两台设备',
      hitKnowledge: true,
      toolFailed: false,
      satisfaction: 'UP',
      status: 'OPEN',
      createdAt: new Date(t - 3600_000).toISOString(),
      updatedAt: new Date(t - 3500_000).toISOString(),
      lastMessageAt: new Date(t - 3400_000).toISOString(),
    },
    {
      id: 'tkt_002',
      sessionId: 'sess_b2',
      userMask: '用户 139****6622',
      intent: 'ORDER',
      summary: '查询订单物流时效（MCP 超时降级）',
      hitKnowledge: false,
      toolFailed: true,
      satisfaction: 'DOWN',
      status: 'OPEN',
      createdAt: new Date(t - 7200_000).toISOString(),
      updatedAt: new Date(t - 7000_000).toISOString(),
      lastMessageAt: new Date(t - 6900_000).toISOString(),
    },
    {
      id: 'tkt_003',
      sessionId: 'sess_c3',
      userMask: '用户 137****1100',
      intent: 'AFTER_SALE',
      summary: '7 日无理由退货条件确认',
      hitKnowledge: true,
      toolFailed: false,
      satisfaction: 'NONE',
      status: 'TAKEN',
      createdAt: new Date(t - 86400_000).toISOString(),
      updatedAt: new Date(t - 80000_000).toISOString(),
      lastMessageAt: new Date(t - 79000_000).toISOString(),
    },
    {
      id: 'tkt_004',
      sessionId: 'sess_d4',
      userMask: '用户 136****9988',
      intent: 'POLICY',
      summary: '无检索依据拒答后追问保修范围',
      hitKnowledge: false,
      toolFailed: false,
      satisfaction: 'NONE',
      status: 'OPEN',
      createdAt: new Date(t - 1800_000).toISOString(),
      updatedAt: new Date(t - 1700_000).toISOString(),
      lastMessageAt: new Date(t - 1600_000).toISOString(),
    },
  ]

  const faqs: FaqItem[] = [
    {
      id: 'faq_001',
      question: '智听 Pro 支持同时连接几台设备？',
      answer: '支持两台设备快速切换；同一时间仅一路音频输出。详见说明书 2.3 节。',
      productIds: ['p-1001'],
      status: 'PUBLISHED',
      version: 2,
      indexJobStatus: 'SUCCESS',
      effectiveFrom: new Date(t - 7 * 86400_000).toISOString(),
      createdAt: new Date(t - 14 * 86400_000).toISOString(),
      updatedAt: new Date(t - 2 * 86400_000).toISOString(),
    },
    {
      id: 'faq_002',
      question: '签收后多少天可以无理由退货？',
      answer: '未激活商品签收 7 日内可申请无理由退货；激活后按质保政策处理。',
      productIds: [],
      status: 'PENDING_REVIEW',
      version: 1,
      indexJobStatus: 'IDLE',
      createdAt: new Date(t - 86400_000).toISOString(),
      updatedAt: new Date(t - 86000_000).toISOString(),
    },
    {
      id: 'faq_003',
      question: '如何查看订单物流？',
      answer: '可在订单详情查看物流时间线；实时节点由受控 MCP 工具查询（演示）。',
      productIds: [],
      status: 'DRAFT',
      version: 1,
      indexJobStatus: 'IDLE',
      createdAt: new Date(t - 3600_000).toISOString(),
      updatedAt: new Date(t - 3600_000).toISOString(),
    },
  ]

  return { tickets, faqs }
}

/** 本地记录缺失或无法解析时回退种子，只检查 tickets/faqs 字段是否存在。 */
function load(): DbState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return seed()
    const parsed = JSON.parse(raw) as DbState
    if (!parsed.tickets || !parsed.faqs) return seed()
    return parsed
  } catch {
    return seed()
  }
}

function save() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(db))
}

let db = load()

/** 对演示工单按关键词、意图、满意度、知识命中和工具失败过滤，按最后消息时间排序后分页。 */
export async function listConsultTickets(
  query: ConsultQuery = {},
): Promise<PageResult<ConsultTicket>> {
  await delay(220)
  const page = query.page || 1
  const size = query.size || 20
  let items = [...db.tickets]
  if (query.q?.trim()) {
    const q = query.q.trim().toLowerCase()
    items = items.filter(
      (t) =>
        t.summary.toLowerCase().includes(q) ||
        t.id.includes(q) ||
        t.sessionId.includes(q) ||
        t.userMask.includes(q),
    )
  }
  if (query.intent) items = items.filter((t) => t.intent === query.intent)
  if (query.satisfaction) items = items.filter((t) => t.satisfaction === query.satisfaction)
  if (query.hitKnowledge === 'yes') items = items.filter((t) => t.hitKnowledge)
  if (query.hitKnowledge === 'no') items = items.filter((t) => !t.hitKnowledge)
  if (query.toolFailed === 'yes') items = items.filter((t) => t.toolFailed)
  if (query.toolFailed === 'no') items = items.filter((t) => !t.toolFailed)
  items.sort((a, b) => +new Date(b.lastMessageAt) - +new Date(a.lastMessageAt))
  const total = items.length
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total, page, size }
}

export async function listFaqs(status?: FaqStatus | ''): Promise<FaqItem[]> {
  await delay(200)
  let items = [...db.faqs]
  if (status) items = items.filter((f) => f.status === status)
  return items.sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt))
}

/** 问题和答案不能为空；更新时按原始输入是否变化决定版本加一，新建以草稿状态保存。 */
export async function saveFaq(
  input: Partial<FaqItem> & { question: string; answer: string },
): Promise<FaqItem> {
  await delay(240)
  if (!input.question.trim()) throw new Error('问题不能为空')
  if (!input.answer.trim()) throw new Error('答案不能为空')

  if (input.id) {
    const idx = db.faqs.findIndex((f) => f.id === input.id)
    if (idx < 0) throw new Error('FAQ 不存在')
    const prev = db.faqs[idx]
    const next: FaqItem = {
      ...prev,
      question: input.question.trim(),
      answer: input.answer.trim(),
      productIds: input.productIds ?? prev.productIds,
      status: input.status ?? prev.status,
      effectiveFrom: input.effectiveFrom ?? prev.effectiveFrom,
      version: prev.version + (input.question !== prev.question || input.answer !== prev.answer ? 1 : 0),
      updatedAt: now(),
    }
    db.faqs[idx] = next
    save()
    return structuredClone(next)
  }

  const item: FaqItem = {
    id: uid('faq'),
    question: input.question.trim(),
    answer: input.answer.trim(),
    productIds: input.productIds || [],
    status: 'DRAFT',
    version: 1,
    indexJobStatus: 'IDLE',
    createdAt: now(),
    updatedAt: now(),
  }
  db.faqs.unshift(item)
  save()
  return structuredClone(item)
}

/** 限制草稿/审核/发布/停用之间的动作；发布时提升版本并用 900ms 定时器将模拟索引标为成功。 */
export async function transitionFaq(
  id: string,
  action: 'submit' | 'publish' | 'disable',
): Promise<FaqItem> {
  await delay(220)
  const faq = db.faqs.find((f) => f.id === id)
  if (!faq) throw new Error('FAQ 不存在')

  if (action === 'submit') {
    if (faq.status !== 'DRAFT' && faq.status !== 'DISABLED') throw new Error('仅草稿/停用可提交审核')
    faq.status = 'PENDING_REVIEW'
  } else if (action === 'publish') {
    if (faq.status !== 'PENDING_REVIEW' && faq.status !== 'DISABLED') {
      throw new Error('仅待审核/停用可发布')
    }
    faq.status = 'PUBLISHED'
    faq.effectiveFrom = now()
    faq.indexJobStatus = 'RUNNING'
    faq.version += 1
    save()
    // simulate index job
    window.setTimeout(() => {
      const f = db.faqs.find((x) => x.id === id)
      if (f && f.indexJobStatus === 'RUNNING') {
        f.indexJobStatus = 'SUCCESS'
        f.updatedAt = now()
        save()
      }
    }, 900)
  } else {
    if (faq.status !== 'PUBLISHED') throw new Error('仅已发布可停用')
    faq.status = 'DISABLED'
    faq.indexJobStatus = 'IDLE'
  }
  faq.updatedAt = now()
  save()
  return structuredClone(faq)
}

export function resetSupportDemo() {
  db = seed()
  save()
}
