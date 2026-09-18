export type KnowledgeSourceStatus =
  | 'UPLOADED'
  | 'PARSING'
  | 'INDEXING'
  | 'ACTIVE'
  | 'FAILED'
  | 'NEEDS_REVIEW'

export type KnowledgeJobStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'

export type KnowledgeSource = {
  id: string
  fileName: string
  fileType: 'PDF' | 'DOCX' | 'HTML'
  productId?: string
  productTitle?: string
  version: number
  contentHash: string
  status: KnowledgeSourceStatus
  jobId: string
  sizeBytes: number
  updatedAt: string
  createdAt: string
}

export type KnowledgeJobEvent = {
  at: string
  label: string
  detail?: string
}

export type KnowledgeChunk = {
  id: string
  page: string
  content: string
}

export type KnowledgeJob = {
  id: string
  sourceId: string
  fileName: string
  status: KnowledgeJobStatus
  progress: number
  failReason?: string
  createdAt: string
  updatedAt: string
  timeline: KnowledgeJobEvent[]
  chunks: KnowledgeChunk[]
}

export type KnowledgeSourceQuery = {
  q?: string
  status?: KnowledgeSourceStatus | ''
  productId?: string
  page?: number
  size?: number
}

export const SOURCE_STATUS_LABEL: Record<KnowledgeSourceStatus, string> = {
  UPLOADED: '已上传',
  PARSING: '解析中',
  INDEXING: '索引中',
  ACTIVE: '已激活',
  FAILED: '失败',
  NEEDS_REVIEW: '待复核',
}

export const JOB_STATUS_LABEL: Record<KnowledgeJobStatus, string> = {
  QUEUED: '排队中',
  RUNNING: '运行中',
  SUCCEEDED: '成功',
  FAILED: '失败',
}
