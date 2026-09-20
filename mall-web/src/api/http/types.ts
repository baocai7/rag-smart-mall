export interface ApiEnvelope<T> {
  data: T
  meta?: Record<string, unknown>
  traceId?: string
}

export interface PageMeta {
  page: number
  pageSize: number
  total: number
  totalPages: number
}

export interface CursorMeta {
  hasNext: boolean
  nextCursor?: string
}

export interface FieldError {
  field: string
  code: string
  message: string
}

export interface ApiErrorPayload {
  code: string
  message: string
  traceId?: string
  timestamp?: string
  details?: FieldError[]
  fieldErrors?: Record<string, string>
}

export type ApiErrorKind = 'http' | 'network' | 'timeout' | 'cancelled' | 'contract'

export interface PageResult<T> {
  items: T[]
  meta?: PageMeta
  total?: number
  page?: number
  size?: number
  suggest?: string[]
  degraded?: boolean
  message?: string
  traceId?: string
}
