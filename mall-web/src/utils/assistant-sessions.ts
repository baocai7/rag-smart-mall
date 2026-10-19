import type { ChatMessage } from '@/types/assistant'
import { isSameShanghaiDay } from '@/utils/datetime'

export type AssistantSessionKind = 'GUIDE' | 'CHAT' | 'REFUSED' | 'ORDER'
export type AssistantSessionMode = 'chat' | 'guide'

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
    slots: Record<string, string | number | undefined>
    round: number
    finished: boolean
  }
  /** 从导购槽位提炼的偏好标签，供个人中心展示 */
  preferenceTags?: string[]
}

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

export function listAssistantSessions(userId?: string | null) {
  const list = readStore()[ownerKey(userId)] || []
  return [...list].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
}

export function getAssistantSession(id: string, userId?: string | null) {
  return listAssistantSessions(userId).find((item) => item.id === id) || null
}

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
