import apiClient from './apiClient'
import {
  ADMIN_AI_ENDPOINTS,
  type AdminModelQuery,
  type AdminPromptTemplateQuery,
  type AdminPromptVersionQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface ModelProfileItem {
  id: string
  profileCode: string
  provider: string
  capability: 'CHAT' | 'EMBEDDING' | string
  modelName: string
  baseUrlConfigKey: string
  embeddingDims: number | null
  contextWindow: number | null
  optionsJson: string
  status: 'ACTIVE' | 'INACTIVE' | string
  version: number
}

export interface PromptTemplateItem {
  id: string
  templateCode: string
  name: string
  purpose: string
  status: string
  activeVersionNo: number | null
  createdBy: string
}

export interface PromptVersionItem {
  id: string
  templateCode: string
  versionNo: number
  content: string
  contentHash: string
  variablesSchema: Record<string, unknown>
  status: 'DRAFT' | 'ACTIVE' | 'ARCHIVED' | string
  createdBy: string
  approvedBy: string | null
  createdAt: string
  activatedAt: string | null
}

export interface CreatePromptVersionPayload {
  content: string
  variablesSchema: Record<string, unknown>
}

export const adminAiApi = {
  listModels(query: AdminModelQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.models(query))
      .then((payload) => unwrapEnvelope<ModelProfileItem[]>(payload))
  },

  listTemplates(query: AdminPromptTemplateQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.templates(query))
      .then((payload) => unwrapEnvelope<PromptTemplateItem[]>(payload))
  },

  listVersions(templateCode: string, query: AdminPromptVersionQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.versions(templateCode, query))
      .then((payload) => unwrapEnvelope<PromptVersionItem[]>(payload))
  },

  createDraft(templateCode: string, body: CreatePromptVersionPayload) {
    return apiClient
      .post(ADMIN_AI_ENDPOINTS.createDraft(templateCode), body)
      .then((payload) => unwrapEnvelope<PromptVersionItem>(payload))
  },

  activateVersion(versionId: string) {
    return apiClient
      .post(ADMIN_AI_ENDPOINTS.activateVersion(versionId))
      .then((payload) => unwrapEnvelope<PromptVersionItem>(payload))
  },
}
