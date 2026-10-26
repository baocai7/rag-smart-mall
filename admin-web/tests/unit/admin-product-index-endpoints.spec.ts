import { describe, expect, it } from 'vitest'
import { ADMIN_PRODUCT_INDEX_ENDPOINTS } from '@/api/endpoints'

describe('ADMIN_PRODUCT_INDEX_ENDPOINTS', () => {
  it('jobs omits empty query', () => {
    expect(ADMIN_PRODUCT_INDEX_ENDPOINTS.jobs()).toBe('/admin/catalog/index-jobs')
  })

  it('jobs encodes filters', () => {
    expect(
      ADMIN_PRODUCT_INDEX_ENDPOINTS.jobs({
        productId: '10',
        jobType: 'PRODUCT_UPSERT',
        status: 'FAILED',
        stage: 'WRITE_ES',
        page: 2,
        size: 20,
      }),
    ).toBe(
      '/admin/catalog/index-jobs?productId=10&jobType=PRODUCT_UPSERT&status=FAILED&stage=WRITE_ES&page=2&size=20',
    )
  })

  it('detail and retry encode jobId', () => {
    expect(ADMIN_PRODUCT_INDEX_ENDPOINTS.jobDetail('a/b')).toBe(
      '/admin/catalog/index-jobs/a%2Fb',
    )
    expect(ADMIN_PRODUCT_INDEX_ENDPOINTS.retryJob('99')).toBe(
      '/admin/catalog/index-jobs/99/retry',
    )
  })
})

describe('canRetryProductIndexJob', () => {
  it('allows only FAILED under retry budget', async () => {
    const { canRetryProductIndexJob } = await import('@/api/admin-product-index')
    expect(canRetryProductIndexJob({ status: 'FAILED', retryCount: 0, maxRetry: 3 })).toBe(true)
    expect(canRetryProductIndexJob({ status: 'FAILED', retryCount: 3, maxRetry: 3 })).toBe(false)
    expect(canRetryProductIndexJob({ status: 'RETRY_WAIT', retryCount: 1, maxRetry: 3 })).toBe(
      false,
    )
  })
})

describe('B05 索引同步原型 (index-sync.html) 与审计联动契约', () => {
  it('审计模块包含 INDEX_REBUILD 与 INDEX_JOB_RETRY 动作映射', async () => {
    const { AUDIT_ACTION_OPTIONS, formatAuditAction } = await import(
      '@/views/governance/audit-data'
    )
    expect(formatAuditAction('INDEX_REBUILD')).toBe('全量重建索引')
    expect(formatAuditAction('INDEX_JOB_RETRY')).toBe('索引作业重试')
    expect(AUDIT_ACTION_OPTIONS.some((opt) => opt.value === 'INDEX_REBUILD')).toBe(true)
  })
})
