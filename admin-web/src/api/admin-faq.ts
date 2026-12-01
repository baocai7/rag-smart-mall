/**
 * FAQ 列表、草稿版本与审核请求封装；只解包响应，不在本地执行审核或 RAG 索引。
 */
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

/** FAQ 文本版本及关联知识索引状态；审核与索引任务状态需分别展示。 */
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

/** 审核响应包含知识来源、版本与索引任务标识；拿到任务 ID 不代表索引已完成。 */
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

/** 草稿内容与调用方读到的 FAQ 版本，用于表达期望版本；冲突由服务端裁决。 */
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
  /** 按商品、状态和页码查询 FAQ；本模块不提供演示回退。 */
  list(query: AdminFaqQuery = {}) {
    return apiClient
      .get(ADMIN_FAQ_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<FaqPageData>(payload))
  },

  /** 读取 FAQ 及其版本列表，供编辑与审核界面使用。 */
  detail(faqId: string) {
    return apiClient
      .get(ADMIN_FAQ_ENDPOINTS.detail(faqId))
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  /** 提交初始问答内容并返回 FAQ 详情；不在前端直接标记已发布。 */
  create(body: CreateFaqPayload) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.create, body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  /** 为既有 FAQ 提交新版本内容，保留 expectedFaqVersion 以检测并发变更。 */
  createVersion(faqId: string, body: FaqDraftPayload) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.createVersion(faqId), body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  /** 整体提交目标草稿的问答与生效范围；路径同时限定 FAQ 与版本。 */
  updateDraft(faqId: string, versionId: string, body: FaqDraftPayload) {
    return apiClient
      .put(ADMIN_FAQ_ENDPOINTS.updateDraft(faqId, versionId), body)
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  /** 提交指定版本进入审核流程，返回更新后的详情。 */
  submitVersion(faqId: string, versionId: string, expectedFaqVersion: number) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.submitVersion(faqId, versionId), { expectedFaqVersion })
      .then((payload) => unwrapEnvelope<FaqDetailData>(payload))
  },

  /** 请求审核发布并取得关联知识与索引任务；后续状态应从服务端继续读取。 */
  approveVersion(faqId: string, versionId: string, expectedFaqVersion: number) {
    return apiClient
      .post(ADMIN_FAQ_ENDPOINTS.approveVersion(faqId, versionId), { expectedFaqVersion })
      .then((payload) => unwrapEnvelope<FaqApprovalResult>(payload))
  },
}
