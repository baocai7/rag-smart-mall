/**
 * 知识来源、内容版本与异步索引任务的请求适配。
 * 本模块只提交/观察服务端操作；状态数组和 canRetry 等函数用于界面提示，不代替服务端校验。
 */
import apiClient from './apiClient'
import { ADMIN_KNOWLEDGE_ENDPOINTS } from './endpoints'
import type {
  AdminKnowledgeChunkPreviewQuery,
  AdminKnowledgeJobQuery,
  AdminKnowledgeSourceQuery,
  AdminKnowledgeVersionQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 知识来源元数据；version 是来源的并发版本，activeVersionNo 是知识内容版本号。 */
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

/** Day39B：服务端即时分块预览，不写 ai_knowledge_chunk */
export interface KnowledgeChunkPreviewItem {
  chunkNo: number
  pageNumber: number | null
  content: string
  contentHash: string
}

export interface KnowledgeChunkPreview {
  title: string
  requiresReview: boolean
  total: number
  items: KnowledgeChunkPreviewItem[]
  page: number
  size: number
}

/** 文件受理回执与解析任务标识；受理成功不代表解析、向量写入或发布完成。 */
export interface KnowledgeFileReceptionResult {
  sourceId: string
  versionId: string
  versionNo: number
  fileId: string
  jobId: string
  jobNo: string
  status: string
}

/** 异步任务快照；stage、status、进度与错误由服务端返回，前端不推进任务。 */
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

export interface KnowledgeVersionActionPayload {
  expectedSourceVersion: number
  confirmation: string
}

export interface KnowledgeVersionRollbackPayload extends KnowledgeVersionActionPayload {
  reason: string
}

export interface KnowledgeVersionActionResult {
  versionId: string
  sourceId: string
  status: string
  sourceVersion: number
  replacedVersionId: string | null
}

export type KnowledgeVersionOperation = 'publish' | 'rollback' | 'disable'

/** 核实原操作的观察结果；UNCONFIRMED 只表示尚未确认，不据此自动重发。 */
export interface KnowledgeVersionActionObservation {
  observation: 'COMMITTED' | 'UNCONFIRMED'
  receipt: { auditId: string; recordedAt: string; result: KnowledgeVersionActionResult } | null
  observedVersionStatus: string
  observedSourceVersion: number
}

export const KNOWLEDGE_SOURCE_STATUSES = ['ENABLED', 'DISABLED'] as const

/** 与后端 KnowledgeSourceWriteService 白名单一致 */
export const KNOWLEDGE_SOURCE_TYPES = [
  'MANUAL',
  'FAQ',
  'PRODUCT_SPEC',
  'AFTER_SALE_POLICY',
  'OTHER',
] as const

export type KnowledgeSourceType = (typeof KNOWLEDGE_SOURCE_TYPES)[number]

export interface CreateKnowledgeSourcePayload {
  sourceCode: string
  sourceType: KnowledgeSourceType | string
  title: string
  description?: string
  productId?: string
}

export interface UpdateKnowledgeSourcePayload {
  sourceType: KnowledgeSourceType | string
  title: string
  /** 显式 null 清空；不可省略 */
  description: string | null
  version: number
}

export interface UpdateKnowledgeSourceProductPayload {
  /** 显式 null 解绑；不可省略字段 */
  productId: string | null
  version: number
}

export interface UpdateKnowledgeSourceStatusPayload {
  status: 'ENABLED' | 'DISABLED' | string
  version: number
}

/** 尚无知识版本时可改元数据 / 改绑商品 */
export function canEditKnowledgeSourceMeta(source: Pick<KnowledgeSourceItem, 'versionCount'>) {
  return source.versionCount === 0
}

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
  /** 分页读取来源元数据，失败向调用方传播，不合成来源记录。 */
  listSources(query: AdminKnowledgeSourceQuery = {}) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.sources(query))
      .then((payload) => unwrapEnvelope<KnowledgeSourcePage>(payload))
  },

  /** 读取指定来源及其当前版本信息，供后续带版本的操作使用。 */
  getSource(sourceId: string) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.sourceDetail(sourceId))
      .then((payload) => unwrapEnvelope<KnowledgeSourceItem>(payload))
  },

  /** 创建来源元数据；上传文件和建立内容版本需另走 uploadVersion。 */
  createSource(body: CreateKnowledgeSourcePayload) {
    return apiClient
      .post(ADMIN_KNOWLEDGE_ENDPOINTS.createSource, body)
      .then((raw) => unwrapEnvelope<KnowledgeSourceItem>(raw))
  },

  /** 带来源版本提交元数据；description 显式 null 表示清空。 */
  updateSource(sourceId: string, body: UpdateKnowledgeSourcePayload) {
    return apiClient
      .patch(ADMIN_KNOWLEDGE_ENDPOINTS.updateSource(sourceId), body)
      .then((raw) => unwrapEnvelope<KnowledgeSourceItem>(raw))
  },

  /** 替换来源的商品关联，productId 显式 null 表示解绑。 */
  updateSourceProduct(sourceId: string, body: UpdateKnowledgeSourceProductPayload) {
    return apiClient
      .put(ADMIN_KNOWLEDGE_ENDPOINTS.updateSourceProduct(sourceId), body)
      .then((raw) => unwrapEnvelope<KnowledgeSourceItem>(raw))
  },

  /** 带来源版本请求启停；是否允许由服务端当前状态决定。 */
  updateSourceStatus(sourceId: string, body: UpdateKnowledgeSourceStatusPayload) {
    return apiClient
      .patch(ADMIN_KNOWLEDGE_ENDPOINTS.updateSourceStatus(sourceId), body)
      .then((raw) => unwrapEnvelope<KnowledgeSourceItem>(raw))
  },

  /** 按指定来源等查询条件读取内容版本分页，区别于任务分页。 */
  listVersions(query: AdminKnowledgeVersionQuery) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.versions(query))
      .then((payload) => unwrapEnvelope<KnowledgeVersionPage>(payload))
  },

  /**
   * Day39B：只读分块预览。扫描 PDF 复核时 `requiresReview=true` 且 items 为空；
   * 不持久化分块，不调用 Embedding/ES。
   */
  previewChunks(versionId: string, query: AdminKnowledgeChunkPreviewQuery = {}) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.chunkPreview(versionId, query))
      .then((raw) => unwrapEnvelope<KnowledgeChunkPreview>(raw))
  },

  /**
   * Day37：multipart 字段名 `file`；成功 HTTP 202。
   * 与商品媒体上传相同，须保留 FormData、禁止被当成 JSON。
   * 60 秒超时只限制本次上传等待，不等于服务端异步任务的执行时限。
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

  /** 读取任务分页快照，本函数不安排轮询或执行 worker。 */
  listJobs(query: AdminKnowledgeJobQuery = {}) {
    return apiClient
      .get(ADMIN_KNOWLEDGE_ENDPOINTS.jobs(query))
      .then((payload) => unwrapEnvelope<KnowledgeIndexJobPage>(payload))
  },

  /** 读取单个任务的最新快照，供页面检查阶段与终态。 */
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

  /**
   * Day40/B08：发布指定知识版本为 ACTIVE。
   * 需传递 expectedSourceVersion 作乐观锁，且必须为 INDEXING 状态、已完成分块与索引校验。
   */
  publishVersion(versionId: string, expectedSourceVersion: number) {
    return apiClient
      .post(ADMIN_KNOWLEDGE_ENDPOINTS.publishVersion(versionId), { expectedSourceVersion, confirmation: `PUBLISH_KNOWLEDGE_VERSION:${versionId}:${expectedSourceVersion}` })
      .then((raw) => unwrapEnvelope<KnowledgeVersionActionResult>(raw))
  },

  /**
   * Day40/B08：回滚指定历史版本（DISABLED）为 ACTIVE。
   * 需传递 expectedSourceVersion 作乐观锁。
   */
  rollbackVersion(versionId: string, expectedSourceVersion: number, reason: string) {
    return apiClient
      .post(ADMIN_KNOWLEDGE_ENDPOINTS.rollbackVersion(versionId), { expectedSourceVersion, confirmation: `ROLLBACK_KNOWLEDGE_VERSION:${versionId}:${expectedSourceVersion}`, reason })
      .then((raw) => unwrapEnvelope<KnowledgeVersionActionResult>(raw))
  },

  /**
   * Day40/B08：停用当前 ACTIVE 版本为 DISABLED。
   * 需传递 expectedSourceVersion 作乐观锁。
   */
  disableVersion(versionId: string, expectedSourceVersion: number) {
    return apiClient
      .post(ADMIN_KNOWLEDGE_ENDPOINTS.disableVersion(versionId), { expectedSourceVersion, confirmation: `DISABLE_KNOWLEDGE_VERSION:${versionId}:${expectedSourceVersion}` })
      .then((raw) => unwrapEnvelope<KnowledgeVersionActionResult>(raw))
  },

  /** 仅核实本人原动作的提交事实；UNCONFIRMED 不等于确定失败，不重发动作。 */
  verifyVersionAction(versionId: string, operation: KnowledgeVersionOperation, expectedSourceVersion: number, reason?: string) {
    const endpoint = {
      publish: ADMIN_KNOWLEDGE_ENDPOINTS.publishVersion,
      rollback: ADMIN_KNOWLEDGE_ENDPOINTS.rollbackVersion,
      disable: ADMIN_KNOWLEDGE_ENDPOINTS.disableVersion,
    }[operation](versionId)
    return apiClient.post(`${endpoint}/result`, {
      expectedSourceVersion,
      confirmation: `${operation.toUpperCase()}_KNOWLEDGE_VERSION:${versionId}:${expectedSourceVersion}`,
      ...(operation === 'rollback' ? { reason } : {}),
    }).then((raw) => unwrapEnvelope<KnowledgeVersionActionObservation>(raw))
  },
}
