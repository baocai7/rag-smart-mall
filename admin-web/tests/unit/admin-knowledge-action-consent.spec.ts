import { beforeEach, describe, expect, it, vi } from 'vitest'
const { post } = vi.hoisted(() => ({ post: vi.fn() }))
vi.mock('@/api/apiClient', () => ({ default: { post } }))
import { adminKnowledgeApi } from '@/api/admin-knowledge'

describe('knowledge action confirmation payloads', () => {
  beforeEach(() => { post.mockReset(); post.mockResolvedValue({ code: '0', data: { versionId: '123', sourceVersion: 5 } }) })
  it('binds publish confirmation to target and source version', async () => {
    const result = await adminKnowledgeApi.publishVersion('123', 4)
    expect(post).toHaveBeenCalledWith('/admin/knowledge/versions/123/publish', { expectedSourceVersion: 4, confirmation: 'PUBLISH_KNOWLEDGE_VERSION:123:4' })
    expect(result.sourceVersion).toBe(5)
  })
  it('binds disable confirmation without adding an unused reason', async () => {
    await adminKnowledgeApi.disableVersion('123', 4)
    expect(post).toHaveBeenCalledWith('/admin/knowledge/versions/123/disable', { expectedSourceVersion: 4, confirmation: 'DISABLE_KNOWLEDGE_VERSION:123:4' })
  })
  it('forwards the supplied rollback reason instead of dropping it', async () => {
    const reason = '合成回滚原因\n恢复核对后的旧资料'
    await adminKnowledgeApi.rollbackVersion('123', 4, reason)
    expect(post).toHaveBeenCalledWith('/admin/knowledge/versions/123/rollback', { expectedSourceVersion: 4, confirmation: 'ROLLBACK_KNOWLEDGE_VERSION:123:4', reason })
  })
  it('preserves a source conflict for the caller to show and refresh', async () => {
    const failure = new Error('Synthetic source conflict'); post.mockRejectedValueOnce(failure)
    await expect(adminKnowledgeApi.rollbackVersion('123', 4, 'Synthetic rollback')).rejects.toBe(failure)
  })
  it.each(['publish', 'disable'] as const)('verifies the original %s payload without resubmitting it', async (operation) => {
    post.mockResolvedValueOnce({ code: '0', data: { observation: 'UNCONFIRMED', receipt: null, observedVersionStatus: 'DISABLED', observedSourceVersion: 8 } })
    const result = await adminKnowledgeApi.verifyVersionAction('123', operation, 4)
    expect(post).toHaveBeenCalledTimes(1)
    expect(post).toHaveBeenCalledWith(`/admin/knowledge/versions/123/${operation}/result`, { expectedSourceVersion: 4, confirmation: `${operation.toUpperCase()}_KNOWLEDGE_VERSION:123:4` })
    expect(result.observation).toBe('UNCONFIRMED'); expect(result.receipt).toBeNull()
  })
  it('keeps the original rollback reason in a POST body when verifying its result', async () => {
    await adminKnowledgeApi.verifyVersionAction('123', 'rollback', 4, '合成原回滚原因')
    expect(post).toHaveBeenCalledWith('/admin/knowledge/versions/123/rollback/result', { expectedSourceVersion: 4, confirmation: 'ROLLBACK_KNOWLEDGE_VERSION:123:4', reason: '合成原回滚原因' })
  })
})
