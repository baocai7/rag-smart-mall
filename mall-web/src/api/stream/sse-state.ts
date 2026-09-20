import type { AssistantSseEvent, AssistantStatus } from '@/types/assistant'

export const SSE_TERMINAL: readonly AssistantStatus[] = [
  'COMPLETED',
  'DEGRADED',
  'FAILED',
  'CANCELLED',
]

export function isTerminalStatus(status: AssistantStatus) {
  return SSE_TERMINAL.includes(status)
}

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

export function rememberEventId(seen: Set<string>, id?: string) {
  if (!id) return false
  if (seen.has(id)) return true
  seen.add(id)
  return false
}
