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

export function isToday(value: string) {
  return isSameShanghaiDay(value)
}

export function clearGuideSessions(userId?: string | null) {
  const key = ownerKey(userId)
  const store = readStore()
  store[key] = (store[key] || []).filter((item) => item.kind !== 'GUIDE')
  writeStore(store)
}
