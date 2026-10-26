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

export interface StaffMemberItem {
  id: string
  userId: string
  name: string
  email: string
  roles: string[]
  warehouseScope: string
  status: 'ACTIVE' | 'DISABLED'
  lastLogin: string
  isLastAdmin?: boolean
}

export interface RbacMatrixRow {
  permission: string
  operator: boolean
  warehouse: boolean
  cs: boolean
  admin: boolean
}

export const INITIAL_STAFF_MEMBERS: StaffMemberItem[] = [
  {
    id: 'staff-1',
    userId: '2114679742506827778',
    name: '运营-小王 (product_ops)',
    email: 'product_ops@mall.com',
    roles: ['PRODUCT_OPERATOR'],
    warehouseScope: '—',
    status: 'ACTIVE',
    lastLogin: '今天 09:12',
  },
  {
    id: 'staff-2',
    userId: '2114679743668649985',
    name: '仓储-老赵 (order_ops)',
    email: 'order_ops@mall.com',
    roles: ['FULFILLMENT_OPERATOR'],
    warehouseScope: '武汉仓',
    status: 'ACTIVE',
    lastLogin: '今天 08:40',
  },
  {
    id: 'staff-3',
    userId: '2114679741328228354',
    name: '客服-小周 (cs_agent)',
    email: 'cs_agent@mall.com',
    roles: ['CUSTOMER_SERVICE'],
    warehouseScope: '—',
    status: 'ACTIVE',
    lastLogin: '今天 20:11',
  },
  {
    id: 'staff-4',
    userId: '2114624918608248833',
    name: '超级管理员 (admin)',
    email: 'admin@mall.com',
    roles: ['PLATFORM_ADMIN'],
    warehouseScope: '全部',
    status: 'ACTIVE',
    lastLogin: '今天 19:58',
    isLastAdmin: true,
  },
  {
    id: 'staff-5',
    userId: '88000001',
    name: '演示客户 (demo_customer)',
    email: 'demo_customer@mall.com',
    roles: ['CUSTOMER'],
    warehouseScope: '—',
    status: 'ACTIVE',
    lastLogin: '08-20 15:33',
  },
]

export const RBAC_MATRIX_DATA: RbacMatrixRow[] = [
  { permission: '商品发布', operator: true, warehouse: false, cs: false, admin: true },
  { permission: '知识发布/回滚', operator: true, warehouse: false, cs: false, admin: true },
  { permission: '发货/库存调整', operator: false, warehouse: true, cs: false, admin: true },
  { permission: '会话接管', operator: false, warehouse: false, cs: true, admin: true },
  { permission: '模型/Prompt 配置', operator: false, warehouse: false, cs: false, admin: true },
  { permission: '审计导出', operator: false, warehouse: false, cs: false, admin: true },
]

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
