import { onUnmounted } from 'vue'

export function useRequestScope() {
  const controllers = new Set<AbortController>()

  function nextSignal() {
    const controller = new AbortController()
    controllers.add(controller)
    return controller.signal
  }

  function cancelAll() {
    for (const controller of controllers) controller.abort()
    controllers.clear()
  }

  onUnmounted(cancelAll)

  return { nextSignal, cancelAll }
}
