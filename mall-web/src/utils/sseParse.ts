/** 旧工具路径的兼容出口，实际流帧解析与事件归一化统一由 api/stream 维护。 */
export { createSseParser } from '@/api/stream/sse-parser'
export type { SseFrame } from '@/api/stream/sse-parser'
export { frameToAssistantEvent } from '@/api/stream/sse-schema'
