import { describe, expect, it } from 'vitest'
import { ADMIN_FAQ_ENDPOINTS } from '@/api/endpoints'

describe('ADMIN_FAQ_ENDPOINTS (B16 FAQ 管理)', () => {
  it('list omits empty query', () => {
    expect(ADMIN_FAQ_ENDPOINTS.list()).toBe('/admin/cs/faqs')
  })

  it('list encodes query parameters', () => {
    expect(
      ADMIN_FAQ_ENDPOINTS.list({
        productId: '10',
        status: 'ACTIVE',
        page: 2,
        size: 15,
      }),
    ).toBe('/admin/cs/faqs?productId=10&status=ACTIVE&page=2&size=15')
  })

  it('create and detail encode path', () => {
    expect(ADMIN_FAQ_ENDPOINTS.create).toBe('/admin/cs/faqs')
    expect(ADMIN_FAQ_ENDPOINTS.detail('1001')).toBe('/admin/cs/faqs/1001')
    expect(ADMIN_FAQ_ENDPOINTS.detail('a/b')).toBe('/admin/cs/faqs/a%2Fb')
  })

  it('version endpoints encode faqId and versionId', () => {
    expect(ADMIN_FAQ_ENDPOINTS.createVersion('101')).toBe('/admin/cs/faqs/101/versions')
    expect(ADMIN_FAQ_ENDPOINTS.updateDraft('101', '201')).toBe(
      '/admin/cs/faqs/101/versions/201',
    )
    expect(ADMIN_FAQ_ENDPOINTS.submitVersion('101', '201')).toBe(
      '/admin/cs/faqs/101/versions/201/submit',
    )
    expect(ADMIN_FAQ_ENDPOINTS.approveVersion('101', '201')).toBe(
      '/admin/cs/faqs/101/versions/201/approve',
    )
  })
})
