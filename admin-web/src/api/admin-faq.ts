import apiClient from './apiClient'
import { ADMIN_FAQ_ENDPOINTS } from './endpoints'
import type { AdminFaqQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface FaqItem {
  id: string
  faqCode: string
  productId: string | null
  title: string
  status: string
  version: number
  activeVersionNo: number | null
  latestVersionNo: number | null
  latestVersionStatus: string | null
  updatedAt: string
}

export interface FaqVersionItem {
  id: string
  versionNo: number
  question: string
  answer: string
  status: string
  knowledgeVersionId: string | null
  knowledgeVersionStatus: string | null
  indexJobId: string | null
  indexJobNo: string | null
  indexJobStatus: string | null
  effectiveFrom: string | null
  effectiveTo: string | null
  createdBy: string
  approvedBy: string | null
  approvedAt: string | null
  createdAt: string
}

export interface FaqDetailData {
  faq: FaqItem
  versions: FaqVersionItem[]
}

export interface FaqPageData {
  items: FaqItem[]
  total: number
  page: number
  size: number
}

export interface FaqApprovalResult {
  faq: FaqDetailData
  knowledgeSourceId: string
  knowledgeVersionId: string
  indexJobId: string
  indexJobNo: string
}

export interface CreateFaqPayload {
  productId?: string | null
  title: string
  question: string
  answer: string
  effectiveFrom?: string | null
  effectiveTo?: string | null
}

export interface FaqDraftPayload {
  expectedFaqVersion: number
  question: string
  answer: string
  effectiveFrom?: string | null
  effectiveTo?: string | null
}

export interface FaqActionPayload {
  expectedFaqVersion: number
}

export const FAQ_STATUSES = [
  'DRAFT',
  'SUBMITTED',
  'ACTIVE',
  'DISABLED',
  'ARCHIVED',
] as const

export const adminFaqApi = {
  list(query: AdminFaqQuery = {}) {
    return apiClient
      .get(ADMIN_FAQ_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<FaqPageData>(payload))
  },

  detail(faqId: string) {
    return apiClient
      .get(ADMIN_FAQ_ENDPOINTS.detail(faqId))
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  create(body: CreateFaqPayload) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.create, body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  createVersion(faqId: string, body: FaqDraftPayload) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.createVersion(faqId), body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  updateDraft(faqId: string, versionId: string, body: FaqDraftPayload) {
    return apiClient
      .put(ADMIN_FAQ_ENDPOINTS.updateDraft(faqId, versionId), body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  submitVersion(faqId: string, versionId: string, expectedFaqVersion: number) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.submitVersion(faqId, versionId), { expectedFaqVersion })
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  approveVersion(faqId: string, versionId: string, expectedFaqVersion: number) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.approveVersion(faqId, versionId), { expectedFaqVersion })
      .then((payload) => unwrapEnvelope<FaqApprovalResult>(payload))
  },
}
