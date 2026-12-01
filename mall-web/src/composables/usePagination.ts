import { computed, ref } from 'vue'
import { UI } from '@/constants/ui'

/** UI 页码从 1 开始，页大小限制在全局范围；setPage 只限制下界，不按 totalPages 自动截断。 */
export function usePagination(initialPage = 1, initialSize = UI.defaultPageSize) {
  const page = ref(initialPage)
  const pageSize = ref(Math.min(UI.maxPageSize, Math.max(1, initialSize)))
  const total = ref(0)

  const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

  function setPage(next: number) {
    page.value = Math.max(1, next)
  }

  function setPageSize(next: number) {
    pageSize.value = Math.min(UI.maxPageSize, Math.max(1, next))
    page.value = 1
  }

  function setTotal(next: number) {
    total.value = Math.max(0, next)
  }

  return { page, pageSize, total, totalPages, setPage, setPageSize, setTotal }
}
