/** Backend admin roles — R3~R6 from PRD */
export type AdminRole = 'CS' | 'OPS' | 'WAREHOUSE' | 'ADMIN'

export type PortalRole = 'CONSUMER'

export type AppRole = PortalRole | AdminRole

/** 应用内归一化用户；前台映射固定消费者角色，管理端演示身份另存于 auth store。 */
export type AuthUser = {
  id: string
  displayName: string
  account: string
  roles: AppRole[]
  realm: 'portal' | 'admin'
}

export type MenuItem = {
  path: string
  title: string
  roles: AdminRole[]
  children?: MenuItem[]
}
