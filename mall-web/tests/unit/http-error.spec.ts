import { describe, expect, it } from 'vitest'
import axios, { AxiosError, AxiosHeaders } from 'axios'
import { ApiError, normalizeApiError } from '@/api/http/error'

describe('normalizeApiError', () => {
  it('keeps ApiError instances', () => {
    const error = new ApiError('boom', { code: 'X', kind: 'http', status: 400 })
    expect(normalizeApiError(error)).toBe(error)
  })

  it('maps cancelled axios errors', () => {
    const cancelled = new axios.CanceledError('abort')
    const error = normalizeApiError(cancelled)
    expect(error.kind).toBe('cancelled')
    expect(error.code).toBe('CANCELLED')
  })

  it('maps field errors and retry-after', () => {
    const axiosError = new AxiosError<import('@/api/http/types').ApiErrorPayload>('fail')
    axiosError.response = {
      status: 422,
      statusText: 'Unprocessable Entity',
      headers: new AxiosHeaders({ 'retry-after': '3' }),
      config: axiosError.config ?? { headers: new AxiosHeaders() },
      data: {
        code: 'VALIDATION',
        message: '校验失败',
        traceId: 'tr-1',
        details: [{ field: 'account', code: 'REQUIRED', message: '必填' }],
      },
    }
    const error = normalizeApiError(axiosError)
    expect(error.status).toBe(422)
    expect(error.fieldErrors.account).toBe('必填')
    expect(error.retryAfterSeconds).toBe(3)
    expect(error.traceId).toBe('tr-1')
  })
})
