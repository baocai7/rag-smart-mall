/**
 * 前端通用错误码常量定义
 * 用于统一标识网络请求取消、超时、断网、认证失效及限流等异常场景
 */
export const ErrorCode = {
  /** 请求已被主动取消 */
  Cancelled: 'CANCELLED',
  /** 请求超时 */
  Timeout: 'TIMEOUT',
  /** 网络连接异常 */
  Network: 'NETWORK',
  /** 需要登录后访问 */
  AuthRequired: 'AUTH_REQUIRED',
  /** 登录会话已过期 */
  AuthExpired: 'AUTH_SESSION_EXPIRED',
  /** 触发接口限流 */
  RateLimited: 'RATE_LIMITED',
} as const
