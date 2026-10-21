import apiClient from './apiClient'
import { ADMIN_MODEL_BUDGET_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface ModelBudgetSnapshot {
  chatLimit: number
  chatUsed: number
  embeddingLimit: number
  embeddingUsed: number
  resetsAt: string
}

export const adminModelBudgetApi = {
  getSnapshot() {
    return apiClient
      .get(ADMIN_MODEL_BUDGET_ENDPOINTS.snapshot)
      .then((payload) => unwrapEnvelope<ModelBudgetSnapshot>(payload))
  },
}
