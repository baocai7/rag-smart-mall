/**
 * 响应信封解包 —— 后端返回格式的**唯一适配点**
 *
 * 背景：
 * - C 端 `mall-web` 的后端约定是带信封的响应，`api/http/error.ts` 里的 `unwrapEnvelope`
 *   判定规则为「对象且含 `data` 键 → 取 `payload.data`，否则原样返回」。
 * - `admin-web` 的 `apiClient` 响应拦截器返回的是 `response.data`，也就是 **仍是信封本身**，
 *   所以业务层需要解一层。
 *
 * 用途：业务接口统一调用本函数，使「后端换成裸返回体」时**只改这一个文件**。
 *
 * 若后端最终确定为裸返回（无信封），把本文件改成直接 `return payload as T` 即可，
 * 调用方无需改动。
 */

/** 常见信封形状；仅用于类型提示，不做运行时校验（业务码为字符串，`'0'` 表示成功） */
export interface ApiEnvelope<T> {
  code?: string
  message?: string
  data?: T
  traceId?: string
  timestamp?: string
}

/** 只按 data 键解一层并做类型断言；不验证 T 的字段，也不在这里检查业务成功码。 */
export function unwrapEnvelope<T>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return (payload as ApiEnvelope<T>).data as T
  }
  return payload as T
}
