/**
 * 知识来源 B06 领域模型与原型对齐辅助（对照 mall-ui-prototype/admin/knowledge.html）。
 */

import type { KnowledgeSourceItem } from '@/api/admin-knowledge'

export interface KnowledgeSourceDisplayItem extends KnowledgeSourceItem {
  fileName?: string
  fileSizeText?: string
  uploaderText?: string
  associatedProductName?: string
  chunkCountText?: string
  statusTagLabel: string
  statusTagClass: string
  canRollback?: boolean
  canAudit?: boolean
  canRetry?: boolean
  progressPercent?: number
}

export interface ParsingJobProgress {
  jobNo: string
  fileName: string
  currentStep: number
  progressPercent: number
  progressText: string
  steps: Array<{ label: string; status: 'done' | 'current' | 'wait' }>
}

// 固定来源展示样例，包含本地补充的文件、审核按钮和计数字段，不是接口成功响应。
export const PROTOTYPE_DEMO_SOURCES: KnowledgeSourceDisplayItem[] = [
  {
    id: 'src-proto-01',
    sourceCode: 'MANUAL_ZT_PRO',
    sourceType: 'MANUAL',
    title: '智听 Pro 说明书.pdf',
    description: '智听 Pro 降噪耳机用户使用指南与操作手册',
    productId: 'prod-001',
    associatedProductName: '智听 Pro 降噪耳机',
    fileName: '智听 Pro 说明书.pdf',
    fileSizeText: '2.4 MB',
    uploaderText: '运营-小王',
    status: 'ENABLED',
    version: 3,
    versionCount: 3,
    activeVersionNo: 3,
    chunkCountText: '86',
    statusTagLabel: '已生效',
    statusTagClass: 'tag--green',
    canRollback: true,
    updatedAt: '2026-08-28T11:20:00Z',
  },
  {
    id: 'src-proto-02',
    sourceCode: 'POLICY_ZT_PRO',
    sourceType: 'POLICY',
    title: '智听 Pro 售后政策 v2.1.pdf',
    description: '智听 Pro 耳机质保范围、退换货与联保网点说明',
    productId: 'prod-001',
    associatedProductName: '智听 Pro 降噪耳机',
    fileName: '智听 Pro 售后政策 v2.1.pdf',
    fileSizeText: '860 KB',
    uploaderText: '售后-小李',
    status: 'ENABLED',
    version: 2,
    versionCount: 2,
    activeVersionNo: 2,
    chunkCountText: '24',
    statusTagLabel: '已生效',
    statusTagClass: 'tag--green',
    updatedAt: '2026-08-30T09:12:00Z',
  },
  {
    id: 'src-proto-03',
    sourceCode: 'MANUAL_K87',
    sourceType: 'MANUAL',
    title: '云文档键盘 K87 说明书.pdf',
    description: 'K87 机械键盘三模连接、RGB 灯效与按键映射说明',
    productId: 'prod-003',
    associatedProductName: '云文档机械键盘 K87',
    fileName: '云文档键盘 K87 说明书.pdf',
    fileSizeText: '1.8 MB',
    uploaderText: '运营-小王',
    status: 'ENABLED',
    version: 1,
    versionCount: 1,
    activeVersionNo: null,
    chunkCountText: '—',
    statusTagLabel: '解析中 62%',
    statusTagClass: 'tag--blue',
    progressPercent: 62,
    updatedAt: '2026-09-01T19:40:00Z',
  },
  {
    id: 'src-proto-04',
    sourceCode: 'FAQ_PLATFORM_ALL',
    sourceType: 'FAQ',
    title: '全平台 FAQ 合集.md',
    description: '商城通用运费、开票、收货验机与常见问答',
    productId: null,
    associatedProductName: '全店通用',
    fileName: '全平台 FAQ 合集.md',
    fileSizeText: '120 KB',
    uploaderText: '客服组',
    status: 'ENABLED',
    version: 5,
    versionCount: 5,
    activeVersionNo: 4,
    chunkCountText: '142',
    statusTagLabel: '待审核',
    statusTagClass: 'tag--amber',
    canAudit: true,
    updatedAt: '2026-09-01T17:05:00Z',
  },
  {
    id: 'src-proto-05',
    sourceCode: 'MANUAL_SPEAKER_OLD',
    sourceType: 'MANUAL',
    title: '旧版音箱说明书.docx',
    description: '旧版便携音箱参数说明（排版格式兼容性异常待排查）',
    productId: 'prod-005',
    associatedProductName: '经典有线耳机',
    fileName: '旧版音箱说明书.docx',
    fileSizeText: '3.1 MB',
    uploaderText: '运营-小周',
    status: 'DISABLED',
    version: 1,
    versionCount: 1,
    activeVersionNo: null,
    chunkCountText: '—',
    statusTagLabel: '解析失败',
    statusTagClass: 'tag--red',
    canRetry: true,
    updatedAt: '2026-08-29T15:33:00Z',
  },
]

// 固定解析阶段进度，不随后台任务运行变化，不证明文件已解析或向量化。
export const PROTOTYPE_DEMO_PARSING_JOB: ParsingJobProgress = {
  jobNo: 'KB-JOB-20260901-006',
  fileName: '云文档键盘 K87 说明书.pdf',
  currentStep: 3,
  progressPercent: 62,
  progressText: '向量化进度（53/86 块）',
  steps: [
    { label: '文件提取', status: 'done' },
    { label: '文本切分', status: 'done' },
    { label: '向量化', status: 'current' },
    { label: '写入索引', status: 'wait' },
    { label: '审核生效', status: 'wait' },
  ],
}

// 只组合来源启停与是否有生效版本的展示状态，不读取索引是否就绪。
export function formatKnowledgeStatusTag(status: string, hasActiveVersion: boolean): { label: string; tagClass: string } {
  if (status === 'DISABLED') {
    return { label: '已停用', tagClass: 'tag--gray' }
  }
  if (hasActiveVersion) {
    return { label: '已生效', tagClass: 'tag--green' }
  }
  return { label: '未生效', tagClass: 'tag--amber' }
}
