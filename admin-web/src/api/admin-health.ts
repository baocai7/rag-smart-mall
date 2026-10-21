import apiClient from './apiClient'
import {
  ADMIN_HEALTH_ENDPOINTS,
  type AdminAlertQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface ComponentStatus {
  status: string
}

export interface ModelStatus {
  status: string
  modelName: string
  dimensions?: number
}

export interface QueueStatus {
  name: string
  pending: number
  failed: number
}

export interface FailedTask {
  id: string
  type: string
  target: string
  error: string
  retries: number
  failedAt: string
}

export interface AdminHealthData {
  status: string
  components: Record<string, ComponentStatus>
  models: Record<string, ModelStatus>
  queues: QueueStatus[]
  failedTasks: FailedTask[]
  checkedAt: string
}

export interface AlertEventItem {
  id: string
  alertCode: string
  severity: 'CRITICAL' | 'WARNING' | 'INFO' | string
  component: string
  status: 'OPEN' | 'ACKNOWLEDGED' | 'CLOSED' | string
  metricValue: number | null
  thresholdValue: number | null
  traceId: string | null
  summary: string
  acknowledgedBy: string | null
  acknowledgedAt: string | null
  closedAt: string | null
  createdAt: string
}

export const adminHealthApi = {
  getHealth() {
    return apiClient
      .get(ADMIN_HEALTH_ENDPOINTS.health)
      .then((payload) => unwrapEnvelope<AdminHealthData>(payload))
  },

  listAlerts(query: AdminAlertQuery = {}) {
    return apiClient
      .get(ADMIN_HEALTH_ENDPOINTS.alerts(query))
      .then((payload) => unwrapEnvelope<AlertEventItem[]>(payload))
  },

  acknowledgeAlert(alertId: string) {
    return apiClient
      .post(ADMIN_HEALTH_ENDPOINTS.acknowledgeAlert(alertId))
      .then((payload) => unwrapEnvelope<AlertEventItem>(payload))
  },

  closeAlert(alertId: string) {
    return apiClient
      .post(ADMIN_HEALTH_ENDPOINTS.closeAlert(alertId))
      .then((payload) => unwrapEnvelope<AlertEventItem>(payload))
  },
}
