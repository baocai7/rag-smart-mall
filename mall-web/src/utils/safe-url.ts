/** 仅做单斜杠站内路径与可选字符串前缀检查；不解析 URL、不按完整路径段匹配前缀。 */
export function isSafeReturnUrl(url: unknown, prefix?: string) {
  if (typeof url !== 'string' || !url.startsWith('/') || url.startsWith('//')) return false
  if (prefix && !url.startsWith(prefix)) return false
  return true
}
