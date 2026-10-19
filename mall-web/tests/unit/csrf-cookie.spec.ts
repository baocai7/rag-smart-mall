import { afterEach, describe, expect, it } from 'vitest'
import { readCsrfCookie } from '@/api/http/refresh-client'

afterEach(() => { document.cookie = 'smart_mall_csrf=; Max-Age=0; Path=/' })

describe('CSRF recovery after a full page reload', () => {
  it('reads the double-submit cookie without an in-memory session', () => {
    document.cookie = 'smart_mall_csrf=reload-token; Path=/'
    expect(readCsrfCookie()).toBe('reload-token')
  })

  it('returns no token when the cookie is absent or malformed', () => {
    expect(readCsrfCookie()).toBeUndefined()
    document.cookie = 'smart_mall_csrf=%ZZ; Path=/'
    expect(readCsrfCookie()).toBeUndefined()
  })
})
