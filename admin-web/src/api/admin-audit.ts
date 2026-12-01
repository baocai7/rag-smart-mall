/**
 * 管理端 —— 审计日志与合规导出接口模块。
 *
 * 提供审计日志游标分页查询、导出任务申请、导出详情查询、审批决策及文件下载接口。
 */

import apiClient from './apiClient'
import {
  ADMIN_AUDIT_ENDPOINTS,
  type AdminAuditQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 单条审计日志记录。
 */
export interface AuditEntryItem {
  /** 日志记录 ID */
  id: string
  /** 请求链路追踪 ID */
  traceId: string
  /** 操作人用户 ID */
  actorUserId: string | null
  /** 操作人角色编码 */
  actorRoleCode: string
  /** 操作动作编码 */
  actionCode: string
  /** 操作目标类型 */
  targetType: string
  /** 操作目标 ID */
  targetId: string
  /** 操作结果编码 */
  resultCode: string
  /** 变更前数据快照（JSON 字符串或 null） */
  before: string | null
  /** 变更后数据快照（JSON 字符串或 null） */
  after: string | null
  /** 操作发生时间 */
  createdAt: string
}

/**
 * 审计日志游标分页响应数据。
 */
export interface AuditPageData {
  /** 当前页审计日志列表 */
  items: AuditEntryItem[]
  /** 是否存在下一页 */
  hasMore: boolean
  /** 下一页游标标识，无更多数据时为 null */
  nextCursor: string | null
}

/**
 * 提交审计日志导出申请的请求载荷。
 */
export interface ExportRequestPayload {
  /** 导出原因说明 */
  reason: string
  /** 二次确认文本 */
  confirmationText: string
}

/**
 * 导出申请创建结果。
 */
export interface ExportRequestResult {
  /** 导出任务 ID */
  jobId: number
  /** 导出任务编号 */
  jobNo: string
  /** 导出申请状态 */
  status: string
}

/**
 * 导出申请任务详情。
 */
export interface ExportRequestDetail {
  /** 申请记录 ID */
  id: string
  /** 任务编号 */
  jobNo: string
  /** 任务状态 */
  status: string
  /** 导出执行进度百分比 */
  progressPercent: number
  /** 申请人标识 */
  requestedBy: string | null
  /** 生成的结果文件 ID，未完成时为 null */
  resultFileId: string | null
  /** 创建时间 */
  createdAt: string
  /** 完成时间，未完成时为 null */
  finishedAt: string | null
}

/**
 * 审批审计导出申请的请求载荷。
 */
export interface ExportDecisionPayload {
  /** 是否批准导出 */
  approve: boolean
  /** 审批意见/拒绝原因（可选） */
  reason?: string
}

/**
 * 导出审批操作返回结果。
 */
export interface ExportDecisionResult {
  /** 申请记录 ID */
  requestId: string
  /** 审批后的最新状态 */
  status: string
}

/**
 * 管理端审计日志与导出接口集合。
 */
export const adminAuditApi = {
  /**
   * 游标分页查询审计日志列表。
   *
   * @param query 审计日志筛选条件与分页游标
   * @returns 审计日志分页数据
   */
  list(query: AdminAuditQuery = {}) {
    return apiClient
      .get(ADMIN_AUDIT_ENDPOINTS.list(query))
      .then((payload) => unwrapEnvelope<AuditPageData>(payload))
  },

  /**
   * 发起审计日志导出申请。
   *
   * @param body 导出原因与确认文本
   * @param query 导出范围筛选条件
   * @returns 导出任务创建结果
   */
  requestExport(body: ExportRequestPayload, query: AdminAuditQuery = {}) {
    return apiClient
      .post(ADMIN_AUDIT_ENDPOINTS.exportRequests(query), body)
      .then((payload) => unwrapEnvelope<ExportRequestResult>(payload))
  },

  /**
   * 查询指定审计导出申请的执行详情。
   *
   * @param requestId 导出申请 ID
   * @returns 导出任务详情
   */
  getExportRequest(requestId: string) {
    return apiClient
      .get(ADMIN_AUDIT_ENDPOINTS.exportRequestDetail(requestId))
      .then((payload) => unwrapEnvelope<ExportRequestDetail>(payload))
  },

  /**
   * 对审计导出申请执行审批（通过或驳回）。
   *
   * @param requestId 导出申请 ID
   * @param body 审批决定与可选原因
   * @returns 审批后的申请状态结果
   */
  decideExport(requestId: string, body: ExportDecisionPayload) {
    return apiClient
      .patch(ADMIN_AUDIT_ENDPOINTS.decideExport(requestId), body)
      .then((payload) => unwrapEnvelope<ExportDecisionResult>(payload))
  },

  /**
   * 下载已审批并生成完成的审计导出文件流（Blob）。
   *
   * @param requestId 导出申请 ID
   * @returns 二进制文件响应
   */
  downloadExport(requestId: string) {
    return apiClient.get(ADMIN_AUDIT_ENDPOINTS.downloadExport(requestId), {
      responseType: 'blob',
    })
  },
}
