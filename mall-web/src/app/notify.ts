import { ElMessage } from 'element-plus'

type NotifyPayload = string | { message: string; traceId?: string }

/** 有 traceId 时附在提示末尾，方便定位请求；通知层只展示调用方提供的文案。 */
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
