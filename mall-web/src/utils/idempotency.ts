/** 创建一次请求流程可复用的随机键；同一业务重试需由调用方保留它，重新生成不会形成同键去重。 */
export function createIdempotencyKey() {
  return crypto.randomUUID()
}
