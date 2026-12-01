/**
 * 模型预算读取接口；本模块不发起模型调用，也不执行配额控制。
 */
import apiClient from './apiClient'
import { ADMIN_MODEL_BUDGET_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 服务端调用预算快照；resetsAt 为返回的重置时点，页面不在本地扣减或重置用量。 */
export interface ModelBudgetSnapshot {
  chatLimit: number
  chatUsed: number
  embeddingLimit: number
  embeddingUsed: number
  resetsAt: string
}

export const adminModelBudgetApi = {
  /** 查询 Chat/Embedding 预算与已用量，失败继续抛出，不以 0 或演示值代替。 */
  getSnapshot() {
    return apiClient
      .get(ADMIN_MODEL_BUDGET_ENDPOINTS.snapshot)
      .then((payload) => unwrapEnvelope<ModelBudgetSnapshot>(payload))
  },
}
