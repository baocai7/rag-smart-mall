/**
 * 管理端 —— AI 模型配置与 Prompt 模板管理接口模块。
 *
 * 提供模型档案查询、Prompt 模板列表查询、模板版本查询、创建草稿版本及激活版本等能力。
 * 路径取自 `./endpoints.ts`，响应统一经由 `unwrapEnvelope` 解包。
 */

import apiClient from './apiClient'
import {
  ADMIN_AI_ENDPOINTS,
  type AdminModelQuery,
  type AdminPromptTemplateQuery,
  type AdminPromptVersionQuery,
} from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * AI 模型档案条目。
 */
export interface ModelProfileItem {
  /** 模型档案 ID */
  id: string
  /** 模型配置编码 */
  profileCode: string
  /** 模型提供方（如 OpenAI、DeepSeek 等） */
  provider: string
  /** 模型能力类型（对话 CHAT / 向量嵌入 EMBEDDING 等） */
  capability: 'CHAT' | 'EMBEDDING' | string
  /** 底层模型名称 */
  modelName: string
  /** 基础地址配置键名 */
  baseUrlConfigKey: string
  /** 向量维度（仅嵌入模型有值） */
  embeddingDims: number | null
  /** 上下文窗口大小 */
  contextWindow: number | null
  /** 模型附加参数 JSON 字符串 */
  optionsJson: string
  /** 模型启用状态 */
  status: 'ACTIVE' | 'INACTIVE' | string
  /** 乐观锁版本号 */
  version: number
}

/**
 * Prompt 模板列表项。
 */
export interface PromptTemplateItem {
  /** 模板记录 ID */
  id: string
  /** 模板唯一编码 */
  templateCode: string
  /** 模板名称 */
  name: string
  /** 模板业务用途说明 */
  purpose: string
  /** 模板状态 */
  status: string
  /** 当前激活的版本号，无激活版本时为 null */
  activeVersionNo: number | null
  /** 创建人 */
  createdBy: string
}

/**
 * Prompt 模板版本详情条目。
 */
export interface PromptVersionItem {
  /** 版本记录 ID */
  id: string
  /** 所属模板编码 */
  templateCode: string
  /** 版本号 */
  versionNo: number
  /** Prompt 模板正文内容 */
  content: string
  /** 内容哈希摘要 */
  contentHash: string
  /** 模板变量 Schema 定义 */
  variablesSchema: Record<string, unknown>
  /** 版本状态（草稿 DRAFT / 已激活 ACTIVE / 已归档 ARCHIVED） */
  status: 'DRAFT' | 'ACTIVE' | 'ARCHIVED' | string
  /** 创建人 */
  createdBy: string
  /** 审批激活人 */
  approvedBy: string | null
  /** 创建时间 */
  createdAt: string
  /** 激活时间，未激活时为 null */
  activatedAt: string | null
}

/**
 * 创建 Prompt 草稿版本的请求载荷。
 */
export interface CreatePromptVersionPayload {
  /** Prompt 正文内容 */
  content: string
  /** 模板变量 Schema 约束 */
  variablesSchema: Record<string, unknown>
}

/**
 * 管理端 AI 模型与 Prompt 管理接口集合。
 */
export const adminAiApi = {
  /**
   * 查询 AI 模型档案列表。
   *
   * @param query 筛选查询参数（如能力类型、状态等）
   * @returns 模型档案列表
   */
  listModels(query: AdminModelQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.models(query))
      .then((payload) => unwrapEnvelope<ModelProfileItem[]>(payload))
  },

  /**
   * 查询 Prompt 模板列表。
   *
   * @param query 模板查询条件
   * @returns Prompt 模板列表
   */
  listTemplates(query: AdminPromptTemplateQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.templates(query))
      .then((payload) => unwrapEnvelope<PromptTemplateItem[]>(payload))
  },

  /**
   * 查询指定 Prompt 模板的版本列表。
   *
   * @param templateCode Prompt 模板编码
   * @param query 版本筛选条件
   * @returns 指定模板下的版本列表
   */
  listVersions(templateCode: string, query: AdminPromptVersionQuery = {}) {
    return apiClient
      .get(ADMIN_AI_ENDPOINTS.versions(templateCode, query))
      .then((payload) => unwrapEnvelope<PromptVersionItem[]>(payload))
  },

  /**
   * 为指定 Prompt 模板创建新的草稿版本。
   *
   * @param templateCode Prompt 模板编码
   * @param body 草稿内容及变量 Schema
   * @returns 新建的 Prompt 版本详情
   */
  createDraft(templateCode: string, body: CreatePromptVersionPayload) {
    return apiClient
      .post(ADMIN_AI_ENDPOINTS.createDraft(templateCode), body)
      .then((payload) => unwrapEnvelope<PromptVersionItem>(payload))
  },

  /**
   * 激活指定的 Prompt 版本，使其成为线上生效版本。
   *
   * @param versionId 目标版本 ID
   * @returns 激活后的 Prompt 版本详情
   */
  activateVersion(versionId: string) {
    return apiClient
      .post(ADMIN_AI_ENDPOINTS.activateVersion(versionId))
      .then((payload) => unwrapEnvelope<PromptVersionItem>(payload))
  },
}
