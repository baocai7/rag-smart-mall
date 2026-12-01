/**
 * CSRF Token 读取工具模块：从浏览器 Cookie 中提取常见 CSRF 令牌值。
 */

/** 支持读取的常见 CSRF Cookie 名称列表 */
const CSRF_COOKIE_NAMES = ['XSRF-TOKEN', 'csrf-token', 'CSRF-TOKEN']

/**
 * 从 Cookie 字符串中解析并解码第一个匹配的 CSRF Token。
 * @param cookieSource Cookie 源字符串，默认在浏览器环境下读取 `document.cookie`
 * @returns 解码后的 CSRF Token 字符串，未找到时返回 `undefined`
 */
/** 此兼容工具不读取 smart_mall_csrf；刷新客户端有独立读取逻辑。畸形百分号编码会在解码时抛出。 */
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
