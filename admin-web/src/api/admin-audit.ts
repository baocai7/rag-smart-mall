import apiClient from './apiClient'
import {
  ADMIN_AUDIT_ENDPOINTS,
  type AdminAuditQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

export interface AuditEntryItem {
  id: string
  traceId: string
  actorUserId: string | null
  actorRoleCode: string
  actionCode: string
  targetType: string
  targetId: string
  resultCode: string
  before: string | null
  after: string | null
  createdAt: string
}

export interface AuditPageData {
  items: AuditEntryItem[]
  hasMore: boolean
  nextCursor: string | null
}

export interface ExportRequestPayload {
  reason: string
  confirmationText: string
}

export interface ExportRequestResult {
  jobId: number
  jobNo: string
  status: string
}

export interface ExportRequestDetail {
  id: string
  jobNo: string
  status: string
  progressPercent: number
  requestedBy: string | null
  resultFileId: string | null
  createdAt: string
  finishedAt: string | null
}

export interface ExportDecisionPayload {
  approve: boolean
  reason?: string
}

export interface ExportDecisionResult {
  requestId: string
  status: string
}

export const adminAuditApi = {
  list(query: AdminAuditQuery = {}) {
    return apiClient
      .get(ADMIN_AUDIT_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<AuditPageData>(payload))
  },

  requestExport(body: ExportRequestPayload, query: AdminAuditQuery = {}) {
    return apiClient
      .post(ADMIN_AUDIT_ENDPOINTS.exportRequests(query), body)
      .then((payload) => unwrapEnvelope<ExportRequestResult>(payload))
  },

  getExportRequest(requestId: string) {
    return apiClient
      .get(ADMIN_AUDIT_ENDPOINTS.exportRequestDetail(requestId))
      .then((payload) => unwrapEnvelope<ExportRequestDetail>(payload))
  },

  decideExport(requestId: string, body: ExportDecisionPayload) {
    return apiClient
      .patch(ADMIN_AUDIT_ENDPOINTS.decideExport(requestId), body)
      .then((payload) => unwrapEnvelope<ExportDecisionResult>(payload))
  },

  downloadExport(requestId: string) {
    return apiClient.get(ADMIN_AUDIT_ENDPOINTS.downloadExport(requestId), {
      responseType: 'blob',
    })
  },
}
