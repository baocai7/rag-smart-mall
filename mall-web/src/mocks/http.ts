import { HttpResponse } from 'msw'

export function ok<T>(data: T, status = 200) {
  return HttpResponse.json(
    {
      data,
      traceId: `tr-${Date.now().toString(36)}`,
    },
    { status },
  )
}

export function fail(
  status: number,
  code: string,
  message: string,
  fieldErrors?: Record<string, string>,
) {
  return HttpResponse.json(
    {
      code,
      message,
      traceId: `tr-${Date.now().toString(36)}`,
      fieldErrors,
      details: fieldErrors
        ? Object.entries(fieldErrors).map(([field, text]) => ({
            field,
            code,
            message: text,
          }))
        : undefined,
    },
    { status },
  )
}

export function portalUserId(request: Request): string | null {
  const header = request.headers.get('Authorization')
  if (!header?.toLowerCase().startsWith('bearer ')) return null
  const token = header.slice(7)
  if (token.startsWith('mock-portal-token-')) {
    return `u-${token.slice('mock-portal-token-'.length)}`
  }
  return null
}

export function portalAccount(request: Request): string | null {
  const header = request.headers.get('Authorization')
  if (!header?.toLowerCase().startsWith('bearer ')) return null
  const token = header.slice(7)
  if (token.startsWith('mock-portal-token-')) {
    return token.slice('mock-portal-token-'.length)
  }
  return null
}

export function requirePortalUser(request: Request) {
  const userId = portalUserId(request)
  if (!userId) return { ok: false as const, response: fail(401, 'AUTH_REQUIRED', '请先登录') }
  return { ok: true as const, userId }
}
