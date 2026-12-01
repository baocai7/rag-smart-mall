import { computed, ref } from 'vue'
import { postSseStream } from '@/api/stream/sse-client'
import { isTerminalStatus, nextStatusFromEvent } from '@/api/stream/sse-state'
import { runtimeConfig } from '@/app/runtime-config'
import type { AssistantChatRequest, AssistantSseEvent, AssistantStatus } from '@/types/assistant'

/** 轻量流状态封装：直接发送请求并回调事件，不创建服务端会话、不重放；组件需在适当生命周期调用 stop。 */
export function useSseChat() {
  const status = ref<AssistantStatus>('IDLE')
  const lastEvent = ref<AssistantSseEvent | null>(null)
  let abort: AbortController | null = null

  const busy = computed(() =>
    ['CONNECTING', 'RETRIEVING', 'TOOL_CALLING', 'GENERATING'].includes(status.value),
  )

  // 停止客户端读取并标记 UI 取消；这里没有单独提交服务端取消指令。
  function stop() {
    abort?.abort()
    abort = null
    if (busy.value) status.value = 'CANCELLED'
  }

  async function start(req: AssistantChatRequest, onEvent?: (event: AssistantSseEvent) => void) {
    stop()
    abort = new AbortController()
    status.value = 'CONNECTING'
    try {
      await postSseStream({
        url: `${runtimeConfig.VITE_API_BASE_URL}/assistant/chat/stream`,
        body: req,
        signal: abort.signal,
        onEvent: (event) => {
          if (isTerminalStatus(status.value) && status.value !== 'DEGRADED') return
          status.value = nextStatusFromEvent(status.value, event)
          lastEvent.value = event
          onEvent?.(event)
        },
      })
    } catch {
      if (abort?.signal.aborted) status.value = 'CANCELLED'
      else status.value = 'FAILED'
    } finally {
      abort = null
    }
  }

  return { status, lastEvent, busy, start, stop }
}
