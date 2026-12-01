/**
 * 平台健康与告警请求封装；状态来自响应，前端不会在此执行故障修复。
 */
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

/** 服务端返回的健康快照；checkedAt 表示该快照时间，不保证页面持续实时。 */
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
  /** 读取健康快照；本模块无预设正常数据或失败回退。 */
  getHealth() {
    return apiClient
      .get(ADMIN_HEALTH_ENDPOINTS.health)
      .then((payload) => unwrapEnvelope<AdminHealthData>(payload))
  },

  /** 按状态、级别、组件及条数查询告警事件。 */
  listAlerts(query: AdminAlertQuery = {}) {
    return apiClient
      .get(ADMIN_HEALTH_ENDPOINTS.alerts(query))
      .then((payload) => unwrapEnvelope<AlertEventItem[]>(payload))
  },

  /** 请求将告警标记为已确认；确认记录不等于底层故障已恢复。 */
  acknowledgeAlert(alertId: string) {
    return apiClient
      .post(ADMIN_HEALTH_ENDPOINTS.acknowledgeAlert(alertId))
      .then((payload) => unwrapEnvelope<AlertEventItem>(payload))
  },

  /** 请求关闭告警记录，返回最新事件；实际组件状态仍需核对健康快照。 */
  closeAlert(alertId: string) {
    return apiClient
      .post(ADMIN_HEALTH_ENDPOINTS.closeAlert(alertId))
      .then((payload) => unwrapEnvelope<AlertEventItem>(payload))
  },
}
