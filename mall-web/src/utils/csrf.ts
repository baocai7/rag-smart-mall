const CSRF_COOKIE_NAMES = ['XSRF-TOKEN', 'csrf-token', 'CSRF-TOKEN']

export function readCsrfToken(cookieSource = typeof document === 'undefined' ? '' : document.cookie) {
  if (!cookieSource) return undefined
  for (const part of cookieSource.split(';')) {
    const separator = part.indexOf('=')
    if (separator < 0) continue
    const name = part.slice(0, separator).trim()
    if (!CSRF_COOKIE_NAMES.includes(name)) continue
    const value = decodeURIComponent(part.slice(separator + 1).trim())
    if (value) return value
  }
  return undefined
}
