/** 知识源与任务的本地演示库；文件内容、切片、摘要、版本和任务推进均由预设数据与浏览器定时器模拟，不解析真实文件。 */
import { demoProductDetails } from '@/mocks/demo-data'
import type {
  KnowledgeChunk,
  KnowledgeJob,
  KnowledgeJobEvent,
  KnowledgeSource,
  KnowledgeSourceQuery,
  KnowledgeSourceStatus,
} from '@/types/knowledge'
import type { PageResult } from '@/types/catalog'
import { delay } from '@/api/http'

const STORAGE_KEY = 'zg_admin_knowledge_v1'
const MAX_BYTES = 20 * 1024 * 1024

type DbState = {
  sources: KnowledgeSource[]
  jobs: KnowledgeJob[]
}

/** 对字符串计算简单 32 位滚动散列并拼接展示前缀；虽然标作 sha256，这不是 SHA-256 内容摘要。 */
function hashOf(name: string) {
  let h = 0
  for (let i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) >>> 0
  return `sha256:${h.toString(16).padStart(8, '0')}…`
}

function uid(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`
}

function now() {
  return new Date().toISOString()
}

/** 生成固定三段演示切片，只将文件名放入首段；不读取 PDF、DOCX 或 HTML 内容。 */
function demoChunks(fileName: string): KnowledgeChunk[] {
  return [
    {
      id: uid('chk'),
      page: '1',
      content: `【${fileName}】产品概述：支持主动降噪与多设备切换，适用于通勤与办公场景。`,
    },
    {
      id: uid('chk'),
      page: '2.1',
      content: '长按电源键 2 秒开机；双击右耳切换降噪/通透模式；充电盒白灯表示可用电量。',
    },
    {
      id: uid('chk'),
      page: '3',
      content: '质保期内非人为损坏可申请换新或维修；签收 7 日内未激活可无理由退货（演示文案）。',
    },
  ]
}

function seed(): DbState {
  const p = demoProductDetails[0]
  const t0 = new Date(Date.now() - 86400_000).toISOString()
  const t1 = new Date(Date.now() - 3600_000).toISOString()
  const activeJobId = 'job_demo_active'
  const failJobId = 'job_demo_fail'
  const reviewJobId = 'job_demo_review'

  const sources: KnowledgeSource[] = [
    {
      id: 'src_demo_active',
      fileName: '智听 Pro 产品说明书.pdf',
      fileType: 'PDF',
      productId: p.id,
      productTitle: p.title,
      version: 3,
      contentHash: hashOf('manual-v3'),
      status: 'ACTIVE',
      jobId: activeJobId,
      sizeBytes: 1_240_000,
      createdAt: t0,
      updatedAt: t0,
    },
    {
      id: 'src_demo_fail',
      fileName: '损坏样例.docx',
      fileType: 'DOCX',
      productId: p.id,
      productTitle: p.title,
      version: 1,
      contentHash: hashOf('broken'),
      status: 'FAILED',
      jobId: failJobId,
      sizeBytes: 220_000,
      createdAt: t1,
      updatedAt: t1,
    },
    {
      id: 'src_demo_review',
      fileName: '售后政策摘要.html',
      fileType: 'HTML',
      productId: demoProductDetails[1]?.id,
      productTitle: demoProductDetails[1]?.title,
      version: 1,
      contentHash: hashOf('policy'),
      status: 'NEEDS_REVIEW',
      jobId: reviewJobId,
      sizeBytes: 48_000,
      createdAt: t1,
      updatedAt: t1,
    },
  ]

  const jobs: KnowledgeJob[] = [
    {
      id: activeJobId,
      sourceId: 'src_demo_active',
      fileName: sources[0].fileName,
      status: 'SUCCEEDED',
      progress: 100,
      createdAt: t0,
      updatedAt: t0,
      timeline: [
        { at: t0, label: '已受理上传' },
        { at: t0, label: '解析完成', detail: '提取 12 页文本' },
        { at: t0, label: '索引写入', detail: 'ES knowledge 索引' },
        { at: t0, label: '激活成功' },
      ],
      chunks: demoChunks(sources[0].fileName),
    },
    {
      id: failJobId,
      sourceId: 'src_demo_fail',
      fileName: sources[1].fileName,
      status: 'FAILED',
      progress: 42,
      failReason: '文档加密或损坏，无法提取文本（演示）',
      createdAt: t1,
      updatedAt: t1,
      timeline: [
        { at: t1, label: '已受理上传' },
        { at: t1, label: '解析失败', detail: '文档加密或损坏，无法提取文本（演示）' },
      ],
      chunks: [],
    },
    {
      id: reviewJobId,
      sourceId: 'src_demo_review',
      fileName: sources[2].fileName,
      status: 'SUCCEEDED',
      progress: 100,
      createdAt: t1,
      updatedAt: t1,
      timeline: [
        { at: t1, label: '已受理上传' },
        { at: t1, label: '解析完成' },
        { at: t1, label: '待人工复核', detail: '命中敏感售后表述，需运营确认' },
      ],
      chunks: demoChunks(sources[2].fileName).slice(0, 2),
    },
  ]

  return { sources, jobs }
}

/** 优先读取本地任务/来源，缺失或损坏时播种；读取并不会自动恢复之前页面重载中断的定时器。 */
function load(): DbState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return seed()
    const parsed = JSON.parse(raw) as DbState
    if (!parsed.sources || !parsed.jobs) return seed()
    return parsed
  } catch {
    return seed()
  }
}

function save() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(db))
}

let db = load()
const runningTimers = new Map<string, number>()

function extType(name: string): KnowledgeSource['fileType'] | null {
  const lower = name.toLowerCase()
  if (lower.endsWith('.pdf')) return 'PDF'
  if (lower.endsWith('.docx')) return 'DOCX'
  if (lower.endsWith('.html') || lower.endsWith('.htm')) return 'HTML'
  return null
}

function pushEvent(job: KnowledgeJob, label: string, detail?: string) {
  const ev: KnowledgeJobEvent = { at: now(), label, detail }
  job.timeline.push(ev)
  job.updatedAt = ev.at
}

function setSourceStatus(sourceId: string, status: KnowledgeSourceStatus) {
  const s = db.sources.find((x) => x.id === sourceId)
  if (!s) return
  s.status = status
  s.updatedAt = now()
}

/** 每次只保留该任务当前计时器，按阶段延迟推进并持久化；只在浏览器运行期间有效，不是服务端持久任务。 */
function simulatePipeline(jobId: string, opts?: { forceFail?: boolean }) {
  if (runningTimers.has(jobId)) {
    window.clearTimeout(runningTimers.get(jobId))
  }

  const tick = (step: number) => {
    const job = db.jobs.find((j) => j.id === jobId)
    if (!job) return
    const source = db.sources.find((s) => s.id === job.sourceId)
    if (!source) return

    if (step === 0) {
      job.status = 'RUNNING'
      job.progress = 15
      setSourceStatus(source.id, 'UPLOADED')
      pushEvent(job, '开始解析')
      save()
      runningTimers.set(jobId, window.setTimeout(() => tick(1), 700))
      return
    }
    if (step === 1) {
      if (opts?.forceFail || /损坏|fail|加密/i.test(job.fileName)) {
        job.status = 'FAILED'
        job.progress = 45
        job.failReason = '文档加密或损坏，无法提取文本（演示）'
        setSourceStatus(source.id, 'FAILED')
        pushEvent(job, '解析失败', job.failReason)
        save()
        runningTimers.delete(jobId)
        return
      }
      job.progress = 55
      setSourceStatus(source.id, 'PARSING')
      pushEvent(job, '解析完成', '提取文本与目录')
      save()
      runningTimers.set(jobId, window.setTimeout(() => tick(2), 700))
      return
    }
    if (step === 2) {
      job.progress = 82
      setSourceStatus(source.id, 'INDEXING')
      pushEvent(job, '写入检索索引')
      save()
      runningTimers.set(jobId, window.setTimeout(() => tick(3), 700))
      return
    }
    job.progress = 100
    job.status = 'SUCCEEDED'
    job.chunks = demoChunks(job.fileName)
    const needsReview = /政策|售后|敏感/i.test(job.fileName)
    const wasRetry = job.timeline.some((e) => e.label.includes('重试'))
    if (wasRetry) source.version += 1
    setSourceStatus(source.id, needsReview ? 'NEEDS_REVIEW' : 'ACTIVE')
    if (needsReview) pushEvent(job, '待人工复核', '内容需运营确认后激活')
    else pushEvent(job, '激活成功')
    source.contentHash = hashOf(`${job.fileName}-${source.version}-${Date.now()}`)
    save()
    runningTimers.delete(jobId)
  }

  tick(0)
}

export async function listKnowledgeSources(
  query: KnowledgeSourceQuery = {},
): Promise<PageResult<KnowledgeSource>> {
  await delay(220)
  const page = query.page || 1
  const size = query.size || 20
  let items = [...db.sources]
  if (query.q?.trim()) {
    const q = query.q.trim().toLowerCase()
    items = items.filter(
      (s) =>
        s.fileName.toLowerCase().includes(q) ||
        s.id.includes(q) ||
        (s.productTitle || '').toLowerCase().includes(q),
    )
  }
  if (query.status) items = items.filter((s) => s.status === query.status)
  if (query.productId) items = items.filter((s) => s.productId === query.productId)
  items.sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt))
  const total = items.length
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total, page, size }
}

export async function listKnowledgeJobs(q?: string): Promise<KnowledgeJob[]> {
  await delay(200)
  let items = [...db.jobs]
  if (q?.trim()) {
    const key = q.trim().toLowerCase()
    items = items.filter(
      (j) => j.id.includes(key) || j.fileName.toLowerCase().includes(key) || j.sourceId.includes(key),
    )
  }
  return items.sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt))
}

export async function getKnowledgeJob(id: string): Promise<KnowledgeJob> {
  await delay(180)
  const job = db.jobs.find((j) => j.id === id)
  if (!job) throw new Error('任务不存在')
  return structuredClone(job)
}

export async function getKnowledgeSource(id: string): Promise<KnowledgeSource> {
  await delay(160)
  const s = db.sources.find((x) => x.id === id)
  if (!s) throw new Error('知识来源不存在')
  return structuredClone(s)
}

export type UploadKnowledgeInput = {
  fileName: string
  sizeBytes: number
  productId?: string
}

/** 仅校验文件名后缀和声明大小，创建本地来源/任务并启动模拟流水线，不上传文件二进制。 */
export async function uploadKnowledgeSource(input: UploadKnowledgeInput): Promise<KnowledgeJob> {
  await delay(400) // accept within ~2s
  const fileType = extType(input.fileName)
  if (!fileType) throw new Error('仅支持 PDF / DOCX / HTML')
  if (input.sizeBytes <= 0) throw new Error('文件为空')
  if (input.sizeBytes > MAX_BYTES) throw new Error('文件超过 20MB 限制')

  const product = demoProductDetails.find((p) => p.id === input.productId)
  const sourceId = uid('src')
  const jobId = uid('job')
  const ts = now()

  const source: KnowledgeSource = {
    id: sourceId,
    fileName: input.fileName,
    fileType,
    productId: product?.id,
    productTitle: product?.title,
    version: 1,
    contentHash: hashOf(`${input.fileName}-${ts}`),
    status: 'UPLOADED',
    jobId,
    sizeBytes: input.sizeBytes,
    createdAt: ts,
    updatedAt: ts,
  }

  const job: KnowledgeJob = {
    id: jobId,
    sourceId,
    fileName: input.fileName,
    status: 'QUEUED',
    progress: 0,
    createdAt: ts,
    updatedAt: ts,
    timeline: [{ at: ts, label: '已受理上传', detail: '异步任务已创建，离开页面不会取消' }],
    chunks: [],
  }

  db.sources.unshift(source)
  db.jobs.unshift(job)
  save()
  simulatePipeline(jobId)
  return structuredClone(job)
}

/** 仅允许失败任务/来源重置后重跑；文件名匹配失败关键词时仍会再次失败。 */
export async function retryKnowledgeJob(jobId: string): Promise<KnowledgeJob> {
  await delay(220)
  const job = db.jobs.find((j) => j.id === jobId)
  const source = job && db.sources.find((s) => s.id === job.sourceId)
  if (!job || !source) throw new Error('任务不存在')
  if (job.status !== 'FAILED' && source.status !== 'FAILED') {
    throw new Error('仅失败任务可重试')
  }
  job.status = 'QUEUED'
  job.progress = 0
  job.failReason = undefined
  job.chunks = []
  pushEvent(job, '重新排队重试')
  setSourceStatus(source.id, 'UPLOADED')
  save()
  // forceFail=false 只关闭强制失败；文件名中的“损坏”、fail 或“加密”仍会触发失败。
  simulatePipeline(jobId, { forceFail: false })
  return structuredClone(job)
}

/** 先清除已记录的模拟计时器，再替换为种子并保存；没有真实入库任务可取消。 */
export function resetKnowledgeDemo() {
  runningTimers.forEach((t) => window.clearTimeout(t))
  runningTimers.clear()
  db = seed()
  save()
}
