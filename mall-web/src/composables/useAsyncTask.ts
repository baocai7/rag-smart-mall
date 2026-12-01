import { ref, type Ref } from 'vue'
import { isCancelledError, normalizeApiError, type ApiError } from '@/api/http/error'
import type { AsyncUiStatus } from '@/types/ui'

function isEmptyResult(value: unknown) {
  if (value == null) return true
  if (Array.isArray(value)) return value.length === 0
  if (typeof value === 'object' && 'items' in value) {
    return !Array.isArray((value as { items: unknown }).items) || (value as { items: unknown[] }).items.length === 0
  }
  return false
}

/** 将带取消信号的异步读取映射为 UI 状态；失败保留已有数据并返回它，取消不会自动改为 idle。 */
export function useAsyncTask<T>(task: (signal: AbortSignal) => Promise<T>) {
  const data = ref<T | null>(null) as Ref<T | null>
  const state = ref<AsyncUiStatus>('idle')
  const error = ref<ApiError | null>(null)
  let controller: AbortController | null = null

  function cancel() {
    controller?.abort()
    controller = null
  }

  /** 新执行先中止上次请求；task 需响应 signal，本实现没有额外的结果序号校验，也不自动随组件卸载取消。 */
  async function execute() {
    cancel()
    controller = new AbortController()
    state.value = 'loading'
    error.value = null
    try {
      const result = await task(controller.signal)
      data.value = result
      state.value = isEmptyResult(result) ? 'empty' : 'success'
      return result
    } catch (caught) {
      if (isCancelledError(caught)) return data.value
      const normalized = normalizeApiError(caught)
      error.value = normalized
      if (normalized.status === 403) state.value = 'forbidden'
      else if (normalized.status === 404) state.value = 'notFound'
      else if (normalized.status === 409) state.value = 'conflict'
      else if (normalized.status === 429) state.value = 'rateLimited'
      else if (normalized.status === 503 || normalized.status === 504) state.value = 'degraded'
      else state.value = 'error'
      return data.value
    } finally {
      controller = null
    }
  }

  return { data, state, error, execute, cancel }
}
