/** 流式基础设施出口：帧拆分、业务事件归一化、POST 传输及状态/事件 ID 辅助函数。 */
export { createSseParser } from './sse-parser'
export type { SseFrame } from './sse-parser'
export { frameToAssistantEvent } from './sse-schema'
export { postSseStream } from './sse-client'
export { isTerminalStatus, nextStatusFromEvent, rememberEventId, SSE_TERMINAL } from './sse-state'
