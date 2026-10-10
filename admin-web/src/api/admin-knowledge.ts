import apiClient from './apiClient'
import { ADMIN_KNOWLEDGE_ENDPOINTS } from './endpoints'
import type {
  AdminKnowledgeJobQuery,
  AdminKnowledgeSourceQuery,
  AdminKnowledgeVersionQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface KnowledgeSourceItem {
  id: string
  sourceCode: string
  productId: string | null
  sourceType: string
  title: string
  description: string | null
  status: string
  version: number
  versionCount: number
  activeVersionNo: number | null
  updatedAt: string
}

export interface KnowledgeSourcePage {
  items: KnowledgeSourceItem[]
  total: number
  page: number
  size: number
}

export interface KnowledgeVersionItem {
  id: string
  sourceId: string
  versionNo: number
  contentHash: string
  status: string
  parserVersion: string | null
  pageCount: number
  charCount: number
  chunkCount: number
  errorCode: string | null
  errorMessage: string | null
  publishedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface KnowledgeVersionPage {
  items: KnowledgeVersionItem[]
  total: number
  page: number
  size: number
}

export interface KnowledgeFileReceptionResult {
  sourceId: string
  versionId: string
  versionNo: number
  fileId: string
  jobId: string
  jobNo: string
  status: string
}

export interface KnowledgeIndexJobItem {
  id: string
  jobNo: string
  versionId: string
  stage: string
  status: string
  progressPercent: number
  retryCount: number
  maxRetry: number
  errorCode: string | null
  errorMessage: string | null
  startedAt: string | null
  finishedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface KnowledgeIndexJobPage {
  items: KnowledgeIndexJobItem[]
  total: number
  page: number
  size: number
}

export interface KnowledgeIndexJobRetryResult {
  jobId: string
  status: string
  nextRetryAt: string | null
}

export const KNOWLEDGE_SOURCE_STATUSES = ['ENABLED', 'DISABLED'] as const

export const KNOWLEDGE_VERSION_STATUSES = [
  'UPLOADED',
  'PARSING',
  'INDEXING',
  'ACTIVE',
  'FAILED',
  'NEEDS_REVIEW',
  'DISABLED',
] as const

export const KNOWLEDGE_JOB_STATUSES = [
  'PENDING',
  'RUNNING',
  'RETRY_WAIT',
  'SUCCEEDED',
  'FAILED',
  'CANCELLED',
] as const

export const KNOWLEDGE_JOB_STAGES = [
  'PENDING',
  'PARSE',
  'SPLIT',
  'EMBED',
  'WRITE_ES',
  'VERIFY',
  'SWITCH_ALIAS',
  'DONE',
] as const

export const KNOWLEDGE_UPLOAD_ACCEPT =
  '.pdf,.docx,.html,.htm,.txt,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document,text/html,text/plain'

/** 与后端 KnowledgeIndexRetryPolicy 一致：仅 FAILED 且未耗尽预算可重试 */
export function canRetryKnowledgeJob(job: Pick<KnowledgeIndexJobItem, 'status' | 'retryCount' | 'maxRetry'>) {
  return job.status === 'FAILED' && job.retryCount < job.maxRetry
}

export const adminKnowledgeApi = {
  listSources(query: AdminKnowledgeSourceQuery = {}) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.sources(query))
      .then((payload) => unwrapEnvelope<KnowledgeSourcePage>(payload))
  },

  listVersions(query: AdminKnowledgeVersionQuery) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.versions(query))
      .then((payload) => unwrapEnvelope<KnowledgeVersionPage>(payload))
  },

  /**
   * Day37：multipart 字段名 `file`；成功 HTTP 202。
   * 与商品媒体上传相同，须保留 FormData、禁止被当成 JSON。
   */
  async uploadVersion(sourceId: string, file: File): Promise<KnowledgeFileReceptionResult> {
    const formData = new FormData()
    formData.append('file', file)
    const raw = await apiClient.post<unknown>(
      ADMIN_KNOWLEDGE_ENDPOINTS.uploadVersion(sourceId),
      formData,
      {
        headers: { 'Content-Type': 'multipart/form-data' },
        transformRequest: [(data: unknown) => data],
        timeout: 60_000,
      },
    )
    return unwrapEnvelope<KnowledgeFileReceptionResult>(raw)
  },

  listJobs(query: AdminKnowledgeJobQuery = {}) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.jobs(query))
      .then((payload) => unwrapEnvelope<KnowledgeIndexJobPage>(payload))
  },

  getJob(jobId: string) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.jobDetail(jobId))
      .then((payload) => unwrapEnvelope<KnowledgeIndexJobItem>(payload))
  },

  /** 成功 HTTP 202；仅登记 RETRY_WAIT，不宣称 worker 已执行 */
  retryJob(jobId: string) {
    return apiClient
      .post(ADMIN_KNOWLEDGE_ENDPOINTS.retryJob(jobId))
      .then((payload) => unwrapEnvelope<KnowledgeIndexJobRetryResult>(payload))
  },
}
