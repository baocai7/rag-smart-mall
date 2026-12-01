import { onMounted, watch } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'

/** Keep filter state in URL so refresh/back restores conditions (FE-PORT-003). */
/** parse/serialize 由页面负责校验与类型转换；默认 replace 避免每次筛选都新增历史，watchRoute 需在 setup 中注册。 */
export function useQueryState<T extends Record<string, string | number | undefined>>(
  defaults: T,
  parse: (query: Record<string, unknown>) => T,
  serialize: (state: T) => LocationQueryRaw,
) {
  const route = useRoute()
  const router = useRouter()

  function read(): T {
    return { ...defaults, ...parse(route.query as Record<string, unknown>) }
  }

  async function write(state: T, replace = true) {
    const query = serialize(state)
    // Drop empty values
    Object.keys(query).forEach((k) => {
      const v = query[k]
      if (v === undefined || v === null || v === '') delete query[k]
    })
    await router[replace ? 'replace' : 'push']({ query })
  }

  return { route, router, read, write, watchRoute: (cb: () => void) => {
    onMounted(cb)
    watch(() => route.query, cb)
  } }
}
