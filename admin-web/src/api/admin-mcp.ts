/**
 * MCP 工具注册表只读请求封装，数据来自服务端响应，无本地演示回退。
 */
import apiClient from './apiClient'
import { ADMIN_MCP_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/** 工具注册与策略快照；Schema/脱敏规则保持响应字符串，前端未在此解析或执行。 */
export interface McpToolItem {
  id: string
  toolCode: string
  name: string
  description: string
  readonly: boolean
  status: string
  versionNo: number
  inputSchema: string
  outputSchema: string
  endpointCode: string
  timeoutMs: number
  retryLimit: number
  concurrencyLimit: number
  cacheTtlSeconds: number
  redactionRulesJson: string
  roleCodes: string[]
}

export const adminMcpApi = {
  /** 可按角色筛选注册信息；此方法不执行 MCP 工具，也不修改工具策略。 */
  list(roleCode?: string) {
    return apiClient
      .get(ADMIN_MCP_ENDPOINTS.tools(roleCode))
      .then((payload) => unwrapEnvelope<McpToolItem[]>(payload))
  },
}
