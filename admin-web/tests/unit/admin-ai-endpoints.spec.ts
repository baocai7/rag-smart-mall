import { describe, expect, it, vi } from 'vitest'
import apiClient from '@/api/apiClient'
import { ADMIN_AI_ENDPOINTS } from '@/api/endpoints'
import { adminAiApi } from '@/api/admin-ai'

describe('ADMIN_AI_ENDPOINTS (B20 模型档案与 B22 Prompt 管理)', () => {
  it('models omits empty query and encodes capability/status', () => {
    expect(ADMIN_AI_ENDPOINTS.models()).toBe('/admin/ai/models')
    expect(
      ADMIN_AI_ENDPOINTS.models({
        capability: 'CHAT',
        status: 'ACTIVE',
      }),
    ).toBe('/admin/ai/models?capability=CHAT&status=ACTIVE')
  })

  it('templates and versions encode paths properly', () => {
    expect(ADMIN_AI_ENDPOINTS.templates()).toBe('/admin/ai/prompt-templates')
    expect(
      ADMIN_AI_ENDPOINTS.templates({ status: 'ENABLED' }),
    ).toBe('/admin/ai/prompt-templates?status=ENABLED')

    expect(ADMIN_AI_ENDPOINTS.versions('RAG_QA')).toBe(
      '/admin/ai/prompt-templates/RAG_QA/versions',
    )
    expect(
      ADMIN_AI_ENDPOINTS.versions('RAG_QA', { status: 'DRAFT' }),
    ).toBe('/admin/ai/prompt-templates/RAG_QA/versions?status=DRAFT')
  })

  it('createDraft and activateVersion encode path parameters', () => {
    expect(ADMIN_AI_ENDPOINTS.createDraft('RAG_QA')).toBe(
      '/admin/ai/prompt-templates/RAG_QA/versions',
    )
    expect(ADMIN_AI_ENDPOINTS.activateVersion('101')).toBe(
      '/admin/ai/prompt-versions/101/activation',
    )
  })

  it('adminAiApi listModels parses model profile list', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
      code: '0',
      data: [
        {
          id: '1',
          profileCode: 'qwen-turbo',
          provider: 'DASHSCOPE',
          capability: 'CHAT',
          modelName: 'qwen-turbo',
          baseUrlConfigKey: 'ai.dashscope.base-url',
          embeddingDims: null,
          contextWindow: 8192,
          optionsJson: '{}',
          status: 'ACTIVE',
          version: 1,
        },
      ],
    } as never)

    const list = await adminAiApi.listModels({ capability: 'CHAT' })
    expect(getSpy).toHaveBeenCalledWith('/admin/ai/models?capability=CHAT')
    expect(list).toHaveLength(1)
    expect(list[0].profileCode).toBe('qwen-turbo')
    expect(list[0].capability).toBe('CHAT')
  })

  it('adminAiApi listTemplates and versions call corresponding endpoints', async () => {
    vi.spyOn(apiClient, 'get')
      .mockResolvedValueOnce({
        code: '0',
        data: [
          {
            id: '10',
            templateCode: 'RAG_QA',
            name: 'RAG 问答主提示词',
            purpose: '生成最终回答',
            status: 'ACTIVE',
            activeVersionNo: 2,
            createdBy: '1001',
          },
        ],
      } as never)
      .mockResolvedValueOnce({
        code: '0',
        data: [
          {
            id: '201',
            templateCode: 'RAG_QA',
            versionNo: 2,
            content: '你是一个智能商城导购助手...',
            contentHash: 'hash-abc',
            variablesSchema: {},
            status: 'ACTIVE',
            createdBy: '1001',
            approvedBy: '1001',
            createdAt: '2026-10-21T01:00:00Z',
            activatedAt: '2026-10-21T01:05:00Z',
          },
        ],
      } as never)

    const templates = await adminAiApi.listTemplates()
    expect(templates).toHaveLength(1)
    expect(templates[0].templateCode).toBe('RAG_QA')

    const versions = await adminAiApi.listVersions('RAG_QA')
    expect(versions).toHaveLength(1)
    expect(versions[0].versionNo).toBe(2)
  })

  it('adminAiApi createDraft and activateVersion post properly', async () => {
    const postSpy = vi.spyOn(apiClient, 'post')
      .mockResolvedValueOnce({
        code: '0',
        data: {
          id: '202',
          templateCode: 'RAG_QA',
          versionNo: 3,
          content: '新版本提示词',
          contentHash: 'hash-def',
          variablesSchema: {},
          status: 'DRAFT',
          createdBy: '1001',
          approvedBy: null,
          createdAt: '2026-10-21T02:00:00Z',
          activatedAt: null,
        },
      } as never)
      .mockResolvedValueOnce({
        code: '0',
        data: {
          id: '202',
          templateCode: 'RAG_QA',
          versionNo: 3,
          content: '新版本提示词',
          contentHash: 'hash-def',
          variablesSchema: {},
          status: 'ACTIVE',
          createdBy: '1001',
          approvedBy: '1001',
          createdAt: '2026-10-21T02:00:00Z',
          activatedAt: '2026-10-21T02:01:00Z',
        },
      } as never)

    const draft = await adminAiApi.createDraft('RAG_QA', {
      content: '新版本提示词',
      variablesSchema: {},
    })
    expect(postSpy).toHaveBeenCalledWith(
      '/admin/ai/prompt-templates/RAG_QA/versions',
      { content: '新版本提示词', variablesSchema: {} },
    )
    expect(draft.status).toBe('DRAFT')

    const activated = await adminAiApi.activateVersion('202')
    expect(postSpy).toHaveBeenCalledWith('/admin/ai/prompt-versions/202/activation')
    expect(activated.status).toBe('ACTIVE')
  })
})
