/** Backend admin roles — R3~R6 from PRD */
export type AdminRole = 'CS' | 'OPS' | 'WAREHOUSE' | 'ADMIN'

export type PortalRole = 'CONSUMER'

export type AppRole = PortalRole | AdminRole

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
