import { describe, expect, it } from 'vitest'
import { readCsrfToken } from '@/utils/csrf'
import { formatYuan } from '@/utils/money'
import { validateUploadFile } from '@/composables/useUpload'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { ApiError } from '@/api/http/error'

describe('readCsrfToken', () => {
  it('reads XSRF-TOKEN without logging it', () => {
    expect(readCsrfToken('theme=light; XSRF-TOKEN=abc%2Fde')).toBe('abc/de')
    expect(readCsrfToken('session=1')).toBeUndefined()
  })
})

describe('formatYuan', () => {
  it('formats display strings only', () => {
    expect(formatYuan('1099.5')).toBe('¥1,099.50')
    expect(formatYuan('not-a-number')).toBe('¥—')
  })
})

describe('validateUploadFile', () => {
  it('rejects disallowed types before upload', () => {
    const file = new File(['x'], 'note.exe', { type: 'application/octet-stream' })
    expect(() => validateUploadFile(file)).toThrow(/文件类型不支持/)
  })
})

describe('useAsyncTask', () => {
  it('maps 429 to rateLimited', async () => {
    const { state, execute } = useAsyncTask(async () => {
      throw new ApiError('too many', { status: 429, code: 'RATE_LIMITED', kind: 'http' })
    })
    await execute()
    expect(state.value).toBe('rateLimited')
  })
})
