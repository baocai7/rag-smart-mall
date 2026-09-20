import { ElMessage } from 'element-plus'

type NotifyPayload = string | { message: string; traceId?: string }

function resolveMessage(payload: NotifyPayload) {
  if (typeof payload === 'string') return payload
  return payload.traceId ? `${payload.message}（${payload.traceId}）` : payload.message
}

export const notify = {
  success(payload: NotifyPayload) {
    ElMessage.success(resolveMessage(payload))
  },
  info(payload: NotifyPayload) {
    ElMessage.info(resolveMessage(payload))
  },
  warning(payload: NotifyPayload) {
    ElMessage.warning(resolveMessage(payload))
  },
  error(payload: NotifyPayload) {
    ElMessage.error(resolveMessage(payload))
  },
}
