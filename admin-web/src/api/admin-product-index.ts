/**
 * 商品索引任务查询与重试受理；不在浏览器中执行 ES 写入或推进任务阶段。
 */
import apiClient from './apiClient'
import { ADMIN_PRODUCT_INDEX_ENDPOINTS } from './endpoints'
import type { AdminProductIndexJobQuery } from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 商品索引异步任务快照；任务状态与 MySQL 商品状态、ES 可见版本不是同一个概念。 */
export interface ProductIndexJobItem {
  id: string
  jobNo: string
  jobType: string
  productId: string
  outboxEventId: string | null
  stage: string
  status: string
  progressPercent: number
  retryCount: number
  maxRetry: number
  targetVersion: string | null
  errorCode: string | null
  errorMessage: string | null
  startedAt: string | null
  finishedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface ProductIndexJobPage {
  items: ProductIndexJobItem[]
  total: number
  page: number
  size: number
}

export interface ProductIndexJobRetryResult {
  jobId: string
  status: string
  nextRetryAt: string | null
}

export const PRODUCT_INDEX_JOB_TYPES = ['PRODUCT_UPSERT', 'PRODUCT_DELETE'] as const

export const PRODUCT_INDEX_JOB_STATUSES = [
  'PENDING',
  'RUNNING',
  'RETRY_WAIT',
  'SUCCEEDED',
  'FAILED',
  'CANCELLED',
] as const

export const PRODUCT_INDEX_JOB_STAGES = [
  'PENDING',
  'PARSE',
  'SPLIT',
  'EMBED',
  'WRITE_ES',
  'VERIFY',
  'SWITCH_ALIAS',
  'DONE',
] as const

/**
 * UI 侧粗判：FAILED 且未耗尽预算。
 * 服务端另校验 outbox=DEAD；列表响应不含 outboxStatus，冲突时以接口 409 为准。
 */
export function canRetryProductIndexJob(
  job: Pick<ProductIndexJobItem, 'status' | 'retryCount' | 'maxRetry'>,
) {
  return job.status === 'FAILED' && job.retryCount < job.maxRetry
}

export const adminProductIndexApi = {
  /** 按商品、类型、阶段和状态等读取任务分页，不触发重建。 */
  listJobs(query: AdminProductIndexJobQuery = {}) {
    return apiClient
      .get(ADMIN_PRODUCT_INDEX_ENDPOINTS.jobs(query))
      .then((raw) => unwrapEnvelope<ProductIndexJobPage>(raw))
  },

  /** 读取单个索引任务的阶段、进度与错误，供页面观察执行结果。 */
  getJob(jobId: string) {
    return apiClient
      .get(ADMIN_PRODUCT_INDEX_ENDPOINTS.jobDetail(jobId))
      .then((raw) => unwrapEnvelope<ProductIndexJobItem>(raw))
  },

  /** 成功 HTTP 202；仅登记 RETRY_WAIT */
  retryJob(jobId: string) {
    return apiClient
      .post(ADMIN_PRODUCT_INDEX_ENDPOINTS.retryJob(jobId))
      .then((raw) => unwrapEnvelope<ProductIndexJobRetryResult>(raw))
  },
}
