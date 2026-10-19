import { describe, expect, it } from 'vitest'
import { ADMIN_KNOWLEDGE_ENDPOINTS } from '@/api/endpoints'

describe('ADMIN_KNOWLEDGE_ENDPOINTS', () => {
  it('sources omits empty query', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.sources()).toBe('/admin/knowledge/sources')
  })

  it('sources encodes filters', () => {
    expect(
      ADMIN_KNOWLEDGE_ENDPOINTS.sources({
        productId: '10',
        status: 'ENABLED',
        page: 2,
        size: 20,
      }),
    ).toBe('/admin/knowledge/sources?productId=10&status=ENABLED&page=2&size=20')
  })

  it('source write paths encode sourceId', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.createSource).toBe('/admin/knowledge/sources')
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.sourceDetail('a/b')).toBe('/admin/knowledge/sources/a%2Fb')
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.updateSource('9')).toBe('/admin/knowledge/sources/9')
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.updateSourceProduct('9')).toBe(
      '/admin/knowledge/sources/9/product',
    )
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.updateSourceStatus('9')).toBe(
      '/admin/knowledge/sources/9/status',
    )
  })

  it('versions requires sourceId and upload encodes path', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.versions({ sourceId: '9', status: 'UPLOADED' })).toBe(
      '/admin/knowledge/versions?sourceId=9&status=UPLOADED',
    )
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.uploadVersion('a/b')).toBe(
      '/admin/knowledge/sources/a%2Fb/versions',
    )
  })

  it('chunkPreview encodes versionId and optional paging', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.chunkPreview('a/b')).toBe(
      '/admin/knowledge/versions/a%2Fb/chunks/preview',
    )
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.chunkPreview('12', { page: 2, size: 20 })).toBe(
      '/admin/knowledge/versions/12/chunks/preview?page=2&size=20',
    )
  })

  it('jobs encodes filters and detail/retry paths', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.jobs()).toBe('/admin/knowledge/jobs')
    expect(
      ADMIN_KNOWLEDGE_ENDPOINTS.jobs({
        versionId: '12',
        status: 'FAILED',
        stage: 'PARSE',
        page: 1,
        size: 20,
      }),
    ).toBe('/admin/knowledge/jobs?versionId=12&status=FAILED&stage=PARSE&page=1&size=20')
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.jobDetail('a/b')).toBe('/admin/knowledge/jobs/a%2Fb')
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.retryJob('99')).toBe('/admin/knowledge/jobs/99/retry')
  })

  it('version action paths encode versionId', () => {
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.publishVersion('101')).toBe(
      '/admin/knowledge/versions/101/publish',
    )
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.rollbackVersion('102')).toBe(
      '/admin/knowledge/versions/102/rollback',
    )
    expect(ADMIN_KNOWLEDGE_ENDPOINTS.disableVersion('103')).toBe(
      '/admin/knowledge/versions/103/disable',
    )
  })
})

describe('knowledge source helpers', () => {
  it('canRetryKnowledgeJob allows only FAILED under retry budget', async () => {
    const { canRetryKnowledgeJob } = await import('@/api/admin-knowledge')
    expect(canRetryKnowledgeJob({ status: 'FAILED', retryCount: 0, maxRetry: 3 })).toBe(true)
    expect(canRetryKnowledgeJob({ status: 'FAILED', retryCount: 3, maxRetry: 3 })).toBe(false)
    expect(canRetryKnowledgeJob({ status: 'RETRY_WAIT', retryCount: 1, maxRetry: 3 })).toBe(false)
  })

  it('canEditKnowledgeSourceMeta only when no versions', async () => {
    const { canEditKnowledgeSourceMeta } = await import('@/api/admin-knowledge')
    expect(canEditKnowledgeSourceMeta({ versionCount: 0 })).toBe(true)
    expect(canEditKnowledgeSourceMeta({ versionCount: 1 })).toBe(false)
  })
})
