import { ref } from 'vue'
import { httpClient } from '@/api/http/client'
import { runtimeConfig } from '@/app/runtime-config'
import { ApiError } from '@/api/http/error'

const DEFAULT_MAX_BYTES = 20 * 1024 * 1024
const DEFAULT_EXTENSIONS = ['.pdf', '.docx', '.png', '.jpg', '.jpeg', '.txt', '.webp']

/** 上传前只按扩展名和文件大小做界面校验，不检查文件真实内容；服务端仍需独立校验。 */
export function validateUploadFile(
  file: File,
  options?: { maxBytes?: number; extensions?: string[] },
) {
  const maxBytes = options?.maxBytes ?? DEFAULT_MAX_BYTES
  const extensions = options?.extensions ?? DEFAULT_EXTENSIONS
  const name = file.name.toLowerCase()
  const ext = name.includes('.') ? name.slice(name.lastIndexOf('.')) : ''
  if (!extensions.includes(ext)) {
    throw new ApiError('文件类型不支持', { code: 'UPLOAD_TYPE', kind: 'contract' })
  }
  if (file.size > maxBytes) {
    throw new ApiError('文件超过大小限制', { code: 'UPLOAD_TOO_LARGE', kind: 'contract' })
  }
}

/** 以 multipart 提交单个文件，向上抛出失败；进度来自上传字节，100% 不代表后续解析或索引任务完成。 */
export function useUpload(url: string) {
  const uploading = ref(false)
  const progress = ref(0)
  const error = ref<ApiError | null>(null)
  let controller: AbortController | null = null

  function cancel() {
    controller?.abort()
    controller = null
    uploading.value = false
  }

  /** 先校验新文件再取消旧上传；校验不通过不会中断已有任务，调用方负责卸载时调用 cancel。 */
  async function upload(file: File) {
    validateUploadFile(file)
    cancel()
    controller = new AbortController()
    uploading.value = true
    progress.value = 0
    error.value = null
    try {
      const body = new FormData()
      body.append('file', file)
      const result = await httpClient.post(url, body, {
        timeout: runtimeConfig.VITE_UPLOAD_TIMEOUT_MS,
        signal: controller.signal,
        onUploadProgress(event) {
          if (!event.total) return
          progress.value = Math.round((event.loaded / event.total) * 100)
        },
      })
      progress.value = 100
      return result
    } catch (caught) {
      if (caught instanceof ApiError) error.value = caught
      throw caught
    } finally {
      uploading.value = false
      controller = null
    }
  }

  return { uploading, progress, error, upload, cancel }
}
