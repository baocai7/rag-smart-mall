/** 商城客服演示页面的咨询、满意度与 FAQ 模型；咨询意图是分类标签，不代表此处调用了意图识别模型。 */
export type ConsultIntent =
  | 'PRODUCT'
  | 'ORDER'
  | 'AFTER_SALE'
  | 'POLICY'
  | 'OTHER'

export type Satisfaction = 'UP' | 'DOWN' | 'NONE'

export type ConsultTicket = {
  id: string
  sessionId: string
  userMask: string
  intent: ConsultIntent
  summary: string
  hitKnowledge: boolean
  toolFailed: boolean
  satisfaction: Satisfaction
  status: 'OPEN' | 'TAKEN' | 'CLOSED'
  createdAt: string
  updatedAt: string
  lastMessageAt: string
}

export type ConsultQuery = {
  q?: string
  intent?: ConsultIntent | ''
  satisfaction?: Satisfaction | ''
  hitKnowledge?: '' | 'yes' | 'no'
  toolFailed?: '' | 'yes' | 'no'
  page?: number
  size?: number
}

export type FaqStatus = 'DRAFT' | 'PENDING_REVIEW' | 'PUBLISHED' | 'DISABLED'

/** FAQ 的发布状态与索引任务状态分开展示，发布标签不能单独证明检索索引已更新。 */
export type FaqItem = {
  id: string
  question: string
  answer: string
  productIds: string[]
  status: FaqStatus
  version: number
  indexJobStatus: 'IDLE' | 'RUNNING' | 'SUCCESS' | 'FAILED'
  effectiveFrom?: string
  updatedAt: string
  createdAt: string
}

export const INTENT_LABEL: Record<ConsultIntent, string> = {
  PRODUCT: '商品咨询',
  ORDER: '订单物流',
  AFTER_SALE: '售后',
  POLICY: '政策规则',
  OTHER: '其他',
}

export const SATISFACTION_LABEL: Record<Satisfaction, string> = {
  UP: '满意',
  DOWN: '不满意',
  NONE: '未评价',
}

export const FAQ_STATUS_LABEL: Record<FaqStatus, string> = {
  DRAFT: '草稿',
  PENDING_REVIEW: '待审核',
  PUBLISHED: '已发布',
  DISABLED: '已停用',
}
