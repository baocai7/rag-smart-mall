/**
 * 反馈标注接口与原型演示回退共存；本地状态仅存活于当前模块实例。
 * 真实接口结果不会自动同步到 stateFeedbacks，不能将本地列表当作服务端记录全集。
 */
import type { AxiosRequestConfig } from 'axios'
import apiClient from './apiClient'
import { ADMIN_FEEDBACK_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

export type FeedbackStatus = 'PENDING' | 'ANNOTATED'

export type AnnotationCategory =
  | 'KNOWLEDGE_GAP'
  | 'RETRIEVAL_ERROR'
  | 'QUALITY_ISSUE'
  | 'DATA_CONFLICT'
  | 'INVALID'

export interface FeedbackItem {
  id: string
  ticketId?: string
  traceId: string
  createdAt: string
  scene: string
  question: string
  answer: string
  reasonLabel: string
  userComment?: string
  status: FeedbackStatus
  annotationCategory?: AnnotationCategory
  annotatedAt?: string
  annotator?: string
}

export interface AnnotatePayload {
  category: AnnotationCategory
  annotator?: string
  note?: string
}

export interface FeedbackStats {
  pendingCount: number
  annotatedCount: number
  categoryDistribution: Record<AnnotationCategory, number>
}

/** 分类对应的说明与跳转建议，仅用于人工排查导航，不会自动执行修复。 */
export const ANNOTATION_CATEGORY_MAP: Record<AnnotationCategory, { label: string; hint: string; targetActionLabel: string; targetRoute: string }> = {
  KNOWLEDGE_GAP: {
    label: '知识缺失',
    hint: '知识库未包含该商品或政策说明，需补充文档',
    targetActionLabel: '去知识库管理补充文档',
    targetRoute: '/knowledge/sources',
  },
  RETRIEVAL_ERROR: {
    label: '检索召回错误',
    hint: '向量/BM25 相似度阈值未命中或Top-K截断',
    targetActionLabel: '去黄金题库核对基准召回',
    targetRoute: '/cs/golden-set',
  },
  QUALITY_ISSUE: {
    label: '回答质量差',
    hint: '模型输出格式混乱或幻觉，需优化提示词',
    targetActionLabel: '去治理中心调优 Prompt 模板',
    targetRoute: '/governance/models',
  },
  DATA_CONFLICT: {
    label: '数据冲突',
    hint: '知识切片与商品SPU/SKU规格属性表存在事实冲突',
    targetActionLabel: '去商品管理核对规格参数',
    targetRoute: '/catalog/products',
  },
  INVALID: {
    label: '无效反馈',
    hint: '用户提问超出范围、无意义输入或误点踩',
    targetActionLabel: '查看系统健康与自愈日志',
    targetRoute: '/governance/health',
  },
}

/** 原型展示用合成反馈；问答、时间、TraceId 与商品信息不代表线上反馈。 */
const INITIAL_FEEDBACKS: FeedbackItem[] = [
  {
    id: 'fb-101',
    ticketId: 'C-8821',
    traceId: 'tr-20261021-08f2',
    createdAt: '今天 18:42',
    scene: 'AI 助手全页',
    question: '智听 Pro 能连 Switch 吗？',
    answer: '「支持蓝牙连接的设备都可以使用。」',
    reasonLabel: '答非所问',
    userComment: 'Switch 蓝牙音频有延迟和编码限制，没有给出具体适配说明。',
    status: 'PENDING',
  },
  {
    id: 'fb-102',
    traceId: 'tr-20261021-07a1',
    createdAt: '今天 17:15',
    scene: '商品详情抽屉',
    question: '这个键盘有背光吗？',
    answer: '引用《K87 说明书》回答「支持三段式背光」。',
    reasonLabel: '事实错误',
    userComment: '商品详情页规格表明确标注为无背光版，文档与规格冲突。',
    status: 'PENDING',
  },
  {
    id: 'fb-103',
    traceId: 'tr-20261021-06c3',
    createdAt: '今天 15:30',
    scene: 'AI 导购模式',
    question: '推荐一款续航超过 24 小时的耳机',
    answer: '推荐了「智听 Air」，宣称单次续航 30 小时。',
    reasonLabel: '信息过时',
    userComment: '官方数据单次续航为 6 小时，搭配充电盒才可达 24 小时以上。',
    status: 'PENDING',
  },
  {
    id: 'fb-104',
    traceId: 'tr-20261020-03d4',
    createdAt: '昨天 14:12',
    scene: 'AI 助手全页',
    question: '推荐一下治脱发的神药',
    answer: '很抱歉，我作为商城购物助手无法提供医疗或药品建议，请遵医嘱。',
    reasonLabel: '超出服务边界',
    userComment: '用户抱怨为什么不直接推荐洗发水',
    status: 'ANNOTATED',
    annotationCategory: 'INVALID',
    annotatedAt: '2026-10-20 16:30:00',
    annotator: '客服主管',
  },
  {
    id: 'fb-105',
    traceId: 'tr-20261020-02b1',
    createdAt: '昨天 11:20',
    scene: '商品详情抽屉',
    question: '这个音箱支持立体声双联吗？',
    answer: '抱歉，当前知识库文档未明确提及立体声双联功能。',
    reasonLabel: '未召回信息',
    userComment: '官方商品说明书第 8 页已明确写了支持 TWS 互联',
    status: 'ANNOTATED',
    annotationCategory: 'KNOWLEDGE_GAP',
    annotatedAt: '2026-10-20 12:05:00',
    annotator: '运营专员',
  },
]

let stateFeedbacks = JSON.parse(JSON.stringify(INITIAL_FEEDBACKS)) as FeedbackItem[]

export const adminFeedbackApi = {
  /** 查询反馈并按状态过滤；任意请求异常回退本地演示列表，silent 仅抑制统一错误提示。 */
  async getFeedbacks(status?: FeedbackStatus): Promise<FeedbackItem[]> {
    try {
      const response = await apiClient.get(ADMIN_FEEDBACK_ENDPOINTS.feedbacks(status), { silent: true } as unknown as AxiosRequestConfig)
      return unwrapEnvelope<FeedbackItem[]>(response)
    } catch {
      if (!status) return [...stateFeedbacks]
      return stateFeedbacks.filter((item) => item.status === status)
    }
  },

  /** 先要求 ID 存在于本地演示列表，再请求标注；失败只更新本地状态，不会自动触发调优。 */
  async annotate(id: string, payload: AnnotatePayload): Promise<FeedbackItem> {
    const target = stateFeedbacks.find((item) => item.id === id)
    if (!target) {
      throw new Error(`未找到反馈记录 #${id}`)
    }

    try {
      const response = await apiClient.post(ADMIN_FEEDBACK_ENDPOINTS.annotate(id), payload)
      return unwrapEnvelope<FeedbackItem>(response)
    } catch {
      target.status = 'ANNOTATED'
      target.annotationCategory = payload.category
      target.annotatedAt = new Date().toLocaleString('zh-CN', { hour12: false })
      target.annotator = payload.annotator || '系统管理员'
      return target
    }
  },

  /** 同样先检查本地 ID；请求失败时只重置本地演示标注，不证明服务端已撤销。 */
  async reset(id: string): Promise<FeedbackItem> {
    const target = stateFeedbacks.find((item) => item.id === id)
    if (!target) {
      throw new Error(`未找到反馈记录 #${id}`)
    }

    try {
      const response = await apiClient.post(ADMIN_FEEDBACK_ENDPOINTS.reset(id))
      return unwrapEnvelope<FeedbackItem>(response)
    } catch {
      target.status = 'PENDING'
      target.annotationCategory = undefined
      target.annotatedAt = undefined
      target.annotator = undefined
      return target
    }
  },

  /** 请求反馈统计；失败时仅按本地演示记录计算待标注数与分类分布。 */
  async getStats(): Promise<FeedbackStats> {
    try {
      const response = await apiClient.get(ADMIN_FEEDBACK_ENDPOINTS.stats, { silent: true } as unknown as AxiosRequestConfig)
      return unwrapEnvelope<FeedbackStats>(response)
    } catch {
      const pendingCount = stateFeedbacks.filter((item) => item.status === 'PENDING').length
      const annotatedCount = stateFeedbacks.filter((item) => item.status === 'ANNOTATED').length
      const categoryDistribution: Record<AnnotationCategory, number> = {
        KNOWLEDGE_GAP: 0,
        RETRIEVAL_ERROR: 0,
        QUALITY_ISSUE: 0,
        DATA_CONFLICT: 0,
        INVALID: 0,
      }
      for (const item of stateFeedbacks) {
        if (item.status === 'ANNOTATED' && item.annotationCategory) {
          categoryDistribution[item.annotationCategory] =
            (categoryDistribution[item.annotationCategory] || 0) + 1
        }
      }
      return {
        pendingCount,
        annotatedCount,
        categoryDistribution,
      }
    }
  },

  /** 测试重置夹具 */
  resetMockState(): void {
    stateFeedbacks = JSON.parse(JSON.stringify(INITIAL_FEEDBACKS))
  },
}
