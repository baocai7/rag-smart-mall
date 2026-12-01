import { onUnmounted } from 'vue'

/** 组件请求作用域：每次创建独立 signal，卸载时统一 abort；完成的控制器直到 cancelAll 才从集合移除。 */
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
