import apiClient from './apiClient'
import { ADMIN_MCP_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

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
  list(roleCode?: string) {
    return apiClient
      .get(ADMIN_MCP_ENDPOINTS.tools(roleCode))
      .then((payload) => unwrapEnvelope<McpToolItem[]>(payload))
  },
}
