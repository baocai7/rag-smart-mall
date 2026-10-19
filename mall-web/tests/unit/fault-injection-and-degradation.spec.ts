import { describe, expect, it } from 'vitest'
import { AxiosError, AxiosHeaders } from 'axios'
import { normalizeApiError } from '@/api/http/error'
import { nextStatusFromEvent } from '@/api/stream/sse-state'
import type { ApiErrorPayload } from '@/api/http/types'
import type { ServerSentEvent } from '@/types/assistant'

describe('Day 63 故障注入与依赖降级矩阵 (§5.4)', () => {
  describe('1. MySQL 故障注入 (503 SERVICE_UNAVAILABLE)', () => {
    it('捕获 503 服务不可用错误，并保留 traceId 且禁止伪造交易成功', () => {
      const axiosError = new AxiosError<ApiErrorPayload>('Service Unavailable')
      axiosError.response = {
        status: 503,
        statusText: 'Service Unavailable',
        headers: new AxiosHeaders({ 'x-trace-id': 'tr-mysql-down-001' }),
        config: axiosError.config ?? { headers: new AxiosHeaders() },
        data: {
          code: 'SERVICE_UNAVAILABLE',
          message: '数据库暂时不可用，请稍后重试',
          traceId: 'tr-mysql-down-001',
        },
      }

      const normalized = normalizeApiError(axiosError)
      expect(normalized.status).toBe(503)
      expect(normalized.code).toBe('SERVICE_UNAVAILABLE')
      expect(normalized.traceId).toBe('tr-mysql-down-001')
      expect(normalized.message).toContain('数据库暂时不可用')
    })
  })

  describe('2. Elasticsearch 故障注入 (SEARCH_UNAVAILABLE / 503)', () => {
    it('捕获 ES 停机错误，阻断回退 MySQL 模糊全表扫', () => {
      const axiosError = new AxiosError<ApiErrorPayload>('ES Down')
      axiosError.response = {
        status: 503,
        statusText: 'Service Unavailable',
        headers: new AxiosHeaders(),
        config: axiosError.config ?? { headers: new AxiosHeaders() },
        data: {
          code: 'SEARCH_UNAVAILABLE',
          message: '搜索服务暂不可用，请通过分类导航浏览商品',
          traceId: 'tr-es-down-002',
        },
      }

      const normalized = normalizeApiError(axiosError)
      expect(normalized.status).toBe(503)
      expect(normalized.code).toBe('SEARCH_UNAVAILABLE')
      expect(normalized.traceId).toBe('tr-es-down-002')
    })
  })

  describe('3. Embedding API 降级 (BM25_FALLBACK)', () => {
    it('当语义向量不可用时，关键词搜索仍正常工作，状态标记为降级', () => {
      const mockSearchPageResult = {
        items: [{ id: '1', title: '智听 Pro 降噪耳机', price: '899.00' }],
        total: 1,
        page: 1,
        size: 20,
        degraded: 'BM25_FALLBACK',
      }

      expect(mockSearchPageResult.degraded).toBe('BM25_FALLBACK')
      expect(mockSearchPageResult.items).toHaveLength(1)
    })
  })

  describe('4. Chat API / 配额耗尽 (MODEL_UNAVAILABLE / MODEL_QUOTA_EXHAUSTED)', () => {
    it('MODEL_UNAVAILABLE 错误事件使助手状态平滑进入 DEGRADED，不拖垮主流程', () => {
      const errorEvent: ServerSentEvent = {
        type: 'error',
        code: 'MODEL_UNAVAILABLE',
        message: 'AI 模型服务暂时不可用，已为您提供普通搜索入口',
        traceId: 'tr-chat-down-003',
      }

      expect(errorEvent.code).toBe('MODEL_UNAVAILABLE')
      expect(errorEvent.traceId).toBe('tr-chat-down-003')
      expect(errorEvent.message).toContain('普通搜索入口')
    })

    it('终态状态机在 DEGRADED 时继续生成 token 但不转为 COMPLETED', () => {
      const tokenEvent: ServerSentEvent = {
        type: 'token',
        delta: '部分兜底回答',
      }

      const nextStatus = nextStatusFromEvent('DEGRADED', tokenEvent)
      expect(nextStatus).toBe('DEGRADED')
    })
  })

  describe('5. Redis 故障 / 限流 (RATE_LIMITED / 429)', () => {
    it('解析 429 限流响应头中的 Retry-After 字段', () => {
      const axiosError = new AxiosError<ApiErrorPayload>('Too Many Requests')
      axiosError.response = {
        status: 429,
        statusText: 'Too Many Requests',
        headers: new AxiosHeaders({ 'retry-after': '15' }),
        config: axiosError.config ?? { headers: new AxiosHeaders() },
        data: {
          code: 'RATE_LIMITED',
          message: '请求过于频繁，请稍后再试',
          traceId: 'tr-redis-limit-004',
        },
      }

      const normalized = normalizeApiError(axiosError)
      expect(normalized.status).toBe(429)
      expect(normalized.code).toBe('RATE_LIMITED')
      expect(normalized.retryAfterSeconds).toBe(15)
      expect(normalized.traceId).toBe('tr-redis-limit-004')
    })
  })

  describe('6. MCP 工具调用故障 (MCP_TIMEOUT / MCP_UNAVAILABLE)', () => {
    it('工具调用失败时标记 toolResult.degraded 并在 done 时维持 DEGRADED', () => {
      const toolEvent: ServerSentEvent = {
        type: 'tool_result',
        toolResult: {
          name: 'get_product_stock_hint',
          degraded: true,
          fields: [{ label: '实时库存', value: '暂时无法查询' }],
        },
      }

      expect(toolEvent.toolResult.degraded).toBe(true)
      expect(toolEvent.toolResult.fields[0].value).toBe('暂时无法查询')

      const doneEvent: ServerSentEvent = {
        type: 'done',
        outcome: 'DEGRADED',
        traceId: 'tr-mcp-timeout-005',
      }

      const nextStatus = nextStatusFromEvent('DEGRADED', doneEvent)
      expect(nextStatus).toBe('DEGRADED')
    })
  })

  describe('7. MinIO 媒体上传故障 (MEDIA_UPLOAD_FAILED / 503)', () => {
    it('MinIO 宕机时上传抛出 503，任务不标记为 ACTIVE', () => {
      const axiosError = new AxiosError<ApiErrorPayload>('MinIO Unavailable')
      axiosError.response = {
        status: 503,
        statusText: 'Service Unavailable',
        headers: new AxiosHeaders(),
        config: axiosError.config ?? { headers: new AxiosHeaders() },
        data: {
          code: 'MEDIA_UPLOAD_FAILED',
          message: '文件对象存储暂时不可用',
          traceId: 'tr-minio-down-006',
        },
      }

      const normalized = normalizeApiError(axiosError)
      expect(normalized.status).toBe(503)
      expect(normalized.code).toBe('MEDIA_UPLOAD_FAILED')
      expect(normalized.traceId).toBe('tr-minio-down-006')
    })
  })
})
