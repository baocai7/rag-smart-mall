export function isSafeReturnUrl(url: unknown, prefix?: string) {
  if (typeof url !== 'string' || !url.startsWith('/') || url.startsWith('//')) return false
  if (prefix && !url.startsWith(prefix)) return false
  return true
}
