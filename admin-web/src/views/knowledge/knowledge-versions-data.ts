/**
 * 知识版本页面的演示来源、版本和差异片段，均为静态展示样例。
 * DEMO_SOURCE 的 ID 用于页面的本地模拟分支，演示发布或回滚不切换真实检索索引。
 */
import type { KnowledgeSourceItem, KnowledgeVersionItem } from '@/api/admin-knowledge'

export interface KnowledgeVersionDisplayItem extends KnowledgeVersionItem {
  citedCount?: string
}

export interface VersionDiffChunk {
  chunkNo: number
  type: 'ADDED' | 'MODIFIED' | 'UNCHANGED'
  pageNumber: number
  title: string
  detail: string
  contentHash: string
}

export const DEMO_SOURCE: KnowledgeSourceItem = {
  id: 'src-demo-01',
  sourceCode: 'MANUAL_ZT_PRO',
  productId: 'prod-001',
  sourceType: 'MANUAL',
  title: '智听 Pro 说明书',
  description: '智听 Pro 降噪耳机用户使用指南与售后质保规范',
  status: 'ENABLED',
  version: 3,
  versionCount: 4,
  activeVersionNo: 3,
  updatedAt: '2026-08-28T11:20:00Z',
}

export const DEMO_VERSIONS: KnowledgeVersionDisplayItem[] = [
  {
    id: 'ver-demo-04',
    sourceId: 'src-demo-01',
    versionNo: 4,
    contentHash: 'a91f4b82c2098741',
    status: 'INDEXING',
    parserVersion: 'v2.1',
    pageCount: 16,
    charCount: 28600,
    chunkCount: 88,
    errorCode: null,
    errorMessage: null,
    publishedAt: null,
    createdAt: '2026-09-01T19:12:00Z',
    updatedAt: '2026-09-01T19:12:00Z',
    citedCount: '—',
  },
  {
    id: 'ver-demo-03',
    sourceId: 'src-demo-01',
    versionNo: 3,
    contentHash: '77b038c11e405629',
    status: 'ACTIVE',
    parserVersion: 'v2.0',
    pageCount: 15,
    charCount: 26400,
    chunkCount: 86,
    errorCode: null,
    errorMessage: null,
    publishedAt: '2026-08-28T11:20:00Z',
    createdAt: '2026-08-28T11:20:00Z',
    updatedAt: '2026-08-28T11:20:00Z',
    citedCount: '312 次',
  },
  {
    id: 'ver-demo-02',
    sourceId: 'src-demo-01',
    versionNo: 2,
    contentHash: '3c4d9a8e2b719463',
    status: 'DISABLED',
    parserVersion: 'v1.9',
    pageCount: 14,
    charCount: 24500,
    chunkCount: 80,
    errorCode: null,
    errorMessage: null,
    publishedAt: '2026-08-10T09:40:00Z',
    createdAt: '2026-08-10T09:40:00Z',
    updatedAt: '2026-08-10T09:40:00Z',
    citedCount: '历史 1,204 次',
  },
  {
    id: 'ver-demo-01',
    sourceId: 'src-demo-01',
    versionNo: 1,
    contentHash: 'e512f7109a48231c',
    status: 'DISABLED',
    parserVersion: 'v1.0',
    pageCount: 12,
    charCount: 21800,
    chunkCount: 76,
    errorCode: null,
    errorMessage: null,
    publishedAt: '2026-07-22T14:05:00Z',
    createdAt: '2026-07-22T14:05:00Z',
    updatedAt: '2026-07-22T14:05:00Z',
    citedCount: '历史 860 次',
  },
]

// 固定增改片段示例，未对用户选中的两份版本执行文本差异计算。
export const DEMO_DIFF_CHUNKS: VersionDiffChunk[] = [
  {
    chunkNo: 1087,
    type: 'ADDED',
    pageNumber: 3,
    title: '固件升级与自适应降噪特性说明',
    detail: '新增蓝牙 5.4 LE Audio 低延迟连接支持及异常电量下的降噪阶梯衰减算法说明。',
    contentHash: 'd89f2a01',
  },
  {
    chunkNo: 1088,
    type: 'ADDED',
    pageNumber: 4,
    title: '低延迟电竞模式连接频段要求',
    detail: '新增 2.4GHz 专有协议 Dongle 适配及麦克风双工上行编码要求。',
    contentHash: 'e71c9b34',
  },
  {
    chunkNo: 1042,
    type: 'MODIFIED',
    pageNumber: 2,
    title: '保修政策细则修订',
    detail: '明确人为液体泼溅不属于免费质保范围条款，进水指示贴纸变红判定为非保。',
    contentHash: 'f45a1c89',
  },
]
