import { reactive, ref } from 'vue'
import { normalizeApiError } from '@/api/http/error'

/** 单实例防重复提交：忙碌时返回 null；失败填充字段/表单错误后仍抛出，供调用方决定后续反馈。 */
export function useFormSubmit<T>() {
  const submitting = ref(false)
  const fieldErrors = reactive<Record<string, string>>({})
  const formError = ref<string | null>(null)

  function resetErrors() {
    for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]
    formError.value = null
  }

  async function submit(task: () => Promise<T>) {
    if (submitting.value) return null
    submitting.value = true
    resetErrors()
    try {
      return await task()
    } catch (caught) {
      const error = normalizeApiError(caught)
      Object.assign(fieldErrors, error.fieldErrors)
      formError.value = error.message
      throw error
    } finally {
      submitting.value = false
    }
  }

  return { submitting, fieldErrors, formError, submit, resetErrors }
}
