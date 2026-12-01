/**
 * 智能助手会话本地持久化与展示辅助模块：
 * 负责按用户维度读写 localStorage 中的问答/导购历史会话、初始化演示会话、推断会话类型与生成副文案。
 */
import type { ChatMessage } from '@/types/assistant'
import { isSameShanghaiDay } from '@/utils/datetime'

/** 助手会话分类：导购 / 问答 / 拒答 / 订单查询 */
export type AssistantSessionKind = 'GUIDE' | 'CHAT' | 'REFUSED' | 'ORDER'
/** 助手交互模式：自由问答 / 导购流程 */
export type AssistantSessionMode = 'chat' | 'guide'

/** 单条本地保存的智能助手会话记录结构 */
export type AssistantSessionRecord = {
  id: string
  title: string
  preview: string
  kind: AssistantSessionKind
  mode: AssistantSessionMode
  updatedAt: string
  messageCount: number
  citationCount: number
  messages?: ChatMessage[]
  /** 导购会话快照（本机恢复用，不含服务端会话） */
  guideSnapshot?: {
    messages: unknown[]
    slots: Record<string, string | number | boolean | string[] | undefined>
    round: number
    finished: boolean
  }
  /** 从导购槽位提炼的偏好标签，供个人中心展示 */
  preferenceTags?: string[]
}

/** 合成的空列表演示记录，部分仅有摘要；不是实际问答、物流查询结果，也不保证可恢复为完整导购消息。 */
export const INITIAL_DEMO_SESSIONS: AssistantSessionRecord[] = [
  {
    id: 'sess-demo-01',
    title: '通勤降噪耳机怎么选？',
    preview: '12 条消息 · 3 个引用来源 · 包含商品对比',
    kind: 'CHAT',
    mode: 'chat',
    updatedAt: new Date(Date.now() - 3600 * 1000 * 2).toISOString(),
    messageCount: 12,
    citationCount: 3,
  },
  {
    id: 'sess-demo-02',
    title: '露营电源选购',
    preview: '3 轮需求确认 · 推荐 3 款 · 推荐已生成',
    kind: 'GUIDE',
    mode: 'guide',
    updatedAt: new Date(Date.now() - 3600 * 1000 * 26).toISOString(),
    messageCount: 6,
    citationCount: 0,
    guideSnapshot: {
      round: 3,
      finished: true,
      messages: [
        { id: 'm-g1', role: 'user', kind: 'text', text: '想找一款露营电源，预算 2000 左右' },
        {
          id: 'm-g2',
          role: 'assistant',
          kind: 'text',
          text: '为您推荐以下适合露营的便携储能电源',
          recommendations: [{ id: 'p1' }, { id: 'p2' }, { id: 'p3' }],
        },
      ],
      slots: { scene: '露营', budget: '2000', capacity: '1000Wh' },
    },
    preferenceTags: ['通勤降噪', '桌面办公', '轻量出行'],
  },
  {
    id: 'sess-demo-03',
    title: '智听 Pro 的保修政策是什么？',
    preview: '4 条消息 · 引用《售后政策 v2.1》',
    kind: 'CHAT',
    mode: 'chat',
    updatedAt: new Date(Date.now() - 3600 * 1000 * 27).toISOString(),
    messageCount: 4,
    citationCount: 1,
  },
  {
    id: 'sess-demo-04',
    title: 'K87 机械键盘支持热插拔与背光吗？',
    preview: '6 条消息 · 引用《K87 说明书》',
    kind: 'CHAT',
    mode: 'chat',
    updatedAt: new Date(Date.now() - 3600 * 1000 * 48).toISOString(),
    messageCount: 6,
    citationCount: 2,
  },
  {
    id: 'sess-demo-05',
    title: '推荐一下治脱发的神药',
    preview: '2 条消息 · 超出购物助手服务边界',
    kind: 'REFUSED',
    mode: 'chat',
    updatedAt: '2026-08-30T14:12:00.000Z',
    messageCount: 2,
    citationCount: 0,
  },
  {
    id: 'sess-demo-06',
    title: '订单 ZG2026082500007 到哪了？',
    preview: '实时物流查询 · 已解决',
    kind: 'ORDER',
    mode: 'chat',
    updatedAt: '2026-08-28T10:05:00.000Z',
    messageCount: 2,
    citationCount: 0,
  },
]

const STORAGE_KEY = 'zg_ai_sessions_v1'
const MAX_SESSIONS = 30

type Store = Record<string, AssistantSessionRecord[]>

function ownerKey(userId?: string | null) {
  return userId?.trim() || '_guest'
}

function readStore(): Store {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw) as Store
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch {
    return {}
  }
}

function writeStore(store: Store) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(store))
}

/** 按本机用户键隔离并按更新时间倒序读取；用户键是存储分组，不是服务端访问控制。 */
export function listAssistantSessions(userId?: string | null) {
  const list = readStore()[ownerKey(userId)] || []
  return [...list].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
}

/** 仅显式调用才在当前分组为空时写入演示会话；不向服务端同步。 */
export function seedDemoSessionsIfEmpty(userId?: string | null): AssistantSessionRecord[] {
  const key = ownerKey(userId)
  const store = readStore()
  if (!store[key] || store[key].length === 0) {
    store[key] = JSON.parse(JSON.stringify(INITIAL_DEMO_SESSIONS))
    writeStore(store)
    return store[key]
  }
  return store[key]
}

export function getAssistantSession(id: string, userId?: string | null) {
  return listAssistantSessions(userId).find((item) => item.id === id) || null
}

/** 同 ID 替换并置顶，最多保留 30 条；写入错误向外传播，不在这里检查记忆偏好开关。 */
export function upsertAssistantSession(
  record: AssistantSessionRecord,
  userId?: string | null,
) {
  const key = ownerKey(userId)
  const store = readStore()
  const next = [record, ...(store[key] || []).filter((item) => item.id !== record.id)].slice(
    0,
    MAX_SESSIONS,
  )
  store[key] = next
  writeStore(store)
  return record
}

export function createAssistantSessionId() {
  return `sess-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
}

export function inferChatKind(text: string, refused?: boolean): AssistantSessionKind {
  if (refused) return 'REFUSED'
  if (/订单|物流|到哪|售后单|包裹/.test(text)) return 'ORDER'
  return 'CHAT'
}

export function sessionKindLabel(kind: AssistantSessionKind) {
  if (kind === 'GUIDE') return '导购'
  if (kind === 'REFUSED') return '已拒答'
  if (kind === 'ORDER') return '订单查询'
  return '商品问答'
}

export function sessionKindClass(kind: AssistantSessionKind) {
  if (kind === 'GUIDE') return 'tag tag--orange'
  if (kind === 'ORDER') return 'tag tag--green'
  return 'tag tag--gray'
}

/** 会话列表副文案：导购优先用本机快照轮次与推荐数，不编造「已下单」。 */
export function sessionPreview(item: AssistantSessionRecord) {
  if (item.kind === 'GUIDE') {
    const snap = item.guideSnapshot
    if (snap) {
      const round = Math.max(0, Number(snap.round) || 0)
      let recCount = 0
      for (const raw of snap.messages) {
        if (!raw || typeof raw !== 'object') continue
        const recs = (raw as { recommendations?: unknown }).recommendations
        if (Array.isArray(recs) && recs.length > recCount) recCount = recs.length
      }
      const parts: string[] = []
      if (round > 0) parts.push(`${round} 轮需求确认`)
      if (recCount > 0) parts.push(`推荐 ${recCount} 款`)
      else if (!snap.finished) parts.push(round > 0 ? '导购筛选中' : '导购进行中')
      if (snap.finished && recCount > 0) parts.push('推荐已生成')
      if (parts.length) return parts.join(' · ')
    }
    return `${item.messageCount} 条消息 · 导购筛选`
  }
  if (item.kind === 'REFUSED') return `${item.messageCount} 条消息 · 超出购物助手服务边界`
  if (item.kind === 'ORDER') return `实时物流查询 · ${item.messageCount} 条消息`
  return `${item.messageCount} 条消息${item.citationCount ? ` · ${item.citationCount} 个引用来源` : ''}`
}

export function isToday(value: string) {
  return isSameShanghaiDay(value)
}

export function removeAssistantSession(id: string, userId?: string | null) {
  const key = ownerKey(userId)
  const store = readStore()
  store[key] = (store[key] || []).filter((item) => item.id !== id)
  writeStore(store)
}

export function clearGuideSessions(userId?: string | null) {
  const key = ownerKey(userId)
  const store = readStore()
  store[key] = (store[key] || []).filter((item) => item.kind !== 'GUIDE')
  writeStore(store)
}

export function clearAllAssistantSessions(userId?: string | null) {
  const key = ownerKey(userId)
  const store = readStore()
  delete store[key]
  writeStore(store)
}

/** 仅序列化当前浏览器分组中的会话，不含服务端全量记录；下载行为由调用方负责。 */
export function exportSessionsJson(userId?: string | null): string {
  const sessions = listAssistantSessions(userId)
  return JSON.stringify(
    {
      exportedAt: new Date().toISOString(),
      userId: ownerKey(userId),
      totalCount: sessions.length,
      sessions,
    },
    null,
    2,
  )
}

