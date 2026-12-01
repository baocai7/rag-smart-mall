import type { AssistantSseEvent, AssistantStatus } from '@/types/assistant'

/** UI 终态集合；DEGRADED 虽为终态标记，仍允许接收后续降级回答 token。 */
export const SSE_TERMINAL: readonly AssistantStatus[] = [
  'COMPLETED',
  'DEGRADED',
  'FAILED',
  'CANCELLED',
]

export function isTerminalStatus(status: AssistantStatus) {
  return SSE_TERMINAL.includes(status)
}

/** 普通终态不再前进；降级状态保留后续 token/done，服务端 status 事件不能直接把本地状态推进终态。 */
export function nextStatusFromEvent(
  current: AssistantStatus,
  event: AssistantSseEvent,
): AssistantStatus {
  if (isTerminalStatus(current) && current !== 'DEGRADED') return current

  switch (event.type) {
    case 'accepted':
      return current === 'IDLE' || current === 'CONNECTING' ? 'RETRIEVING' : current
    case 'status':
      return isTerminalStatus(event.status) ? current : event.status
    case 'token':
      return current === 'DEGRADED' ? current : 'GENERATING'
    case 'refused':
      return 'COMPLETED'
    case 'done':
      if (event.outcome === 'DEGRADED' || current === 'DEGRADED') return 'DEGRADED'
      return 'COMPLETED'
    case 'error':
      return event.code === 'MODEL_UNAVAILABLE' ? 'DEGRADED' : 'FAILED'
    default:
      return current
  }
}

/** true 表示此 ID 已见过；无 ID 返回 false。集合生命周期及大小需由调用方管理。 */
export function rememberEventId(seen: Set<string>, id?: string) {
  if (!id) return false
  if (seen.has(id)) return true
  seen.add(id)
  return false
}
