import apiClient from './apiClient'
import { ADMIN_USER_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 用户接口。
 *
 * 路径取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 当前仅提供「覆盖用户角色」：PUT /admin/users/{userId}/roles。
 */

/** 后端返回：用户角色变更结果 */
export interface UserRoleResponse {
  userId: string
  roleCodes: string[]
  changed: boolean
}

export const adminUserApi = {
  /**
   * 覆盖用户角色：PUT /admin/users/{userId}/roles
   *
   * 请求体形状按后端 `UserRoleResponse` 推断为 `{ roleCodes: string[] }`
   * （后端用 `@RequestBody` 接收入参，字段名与响应中的 `roleCodes` 对应）。
   */
  async replaceUserRoles(userId: string, roleCodes: string[]): Promise<UserRoleResponse> {
    const raw = await apiClient.put<unknown>(ADMIN_USER_ENDPOINTS.replaceRoles(userId), {
      roleCodes,
    })
    return unwrapEnvelope<UserRoleResponse>(raw)
  },
}

export default adminUserApi
