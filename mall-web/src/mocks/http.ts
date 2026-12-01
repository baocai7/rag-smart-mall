/** 为 MSW 构造项目约定的响应信封与演示身份；traceId 和 token 均为本地合成，不执行真实认证。 */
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

/** 错误响应同时提供字段映射与 details 数组，兼容表单错误解析；HTTP 状态由调用方传入。 */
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

/** 只识别 mock-portal-token- 前缀并派生用户 ID，没有签名验证、过期检查或真实令牌解析。 */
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

/** 要求请求带可识别的演示用户标记，否则返回 401；不能用作生产鉴权。 */
export function requirePortalUser(request: Request) {
  const userId = portalUserId(request)
  if (!userId) return { ok: false as const, response: fail(401, 'AUTH_REQUIRED', '请先登录') }
  return { ok: true as const, userId }
}
