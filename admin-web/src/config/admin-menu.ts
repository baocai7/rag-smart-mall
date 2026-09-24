import type { AdminRole, AppRole, MenuItem } from '@/types/auth'
import type { NavMenuItem } from '@/types/menu'
import { hasAnyAdminRole } from '@/types/auth'

/** 本地菜单节点：在契约 `MenuItem` 基础上附加图标（后端暂不下发图标） */
export interface AdminMenuNode extends Omit<MenuItem, 'children'> {
  icon?: string
  children?: AdminMenuNode[]
}

const ALL_ADMIN_ROLES: AdminRole[] = ['ADMIN', 'OPS', 'WAREHOUSE', 'CS']

/**
 * 管理端菜单树（本地配置 + 按角色过滤）
 *
 * 设计说明：
 * - 与 C 端 `mall-web/src/config/admin-menu.ts` 采用同一套做法：**菜单在前端配置，按 `/auth/me` 返回的角色过滤**。
 *   这样后端只需提供用户与角色，不必再下发菜单树。
 * - 路径与 `router/routes.ts` 现有路由**逐一对应**，保证菜单点开不 404。
 * - ⚠️ 这是**过渡菜单**：正式菜单应按 `mall-ui-prototype/admin/*.html`（B00 登录 + B01–B26）
 *   重建，并与 C 端的角色口径对齐后再替换本文件。替换时只改这个文件，`loadFromServer()` 不用动。
 *
 * 若后端将来改为直接下发菜单树，把 `stores/permission.ts` 的 `loadFromServer()` 中
 * `filterMenuByRoles(ADMIN_MENU, ...)` 换成「请求菜单接口 + toNavMenuItems(返回结果)」即可。
 */
export const ADMIN_MENU: AdminMenuNode[] = [
  {
    path: '/home',
    title: '首页',
    icon: 'mdi:home-outline',
    roles: ALL_ADMIN_ROLES,
  },
  {
    path: '/dashboard',
    title: '工作台',
    icon: 'mdi:view-dashboard-outline',
    roles: ALL_ADMIN_ROLES,
    children: [
      { path: '/dashboard/analysis', title: '分析页', icon: 'mdi:chart-line', roles: ALL_ADMIN_ROLES },
      { path: '/dashboard/monitor', title: '监控页', icon: 'mdi:monitor-dashboard', roles: ALL_ADMIN_ROLES },
    ],
  },
  {
    path: '/catalog',
    title: '商品与目录',
    icon: 'mdi:shape-outline',
    roles: ['ADMIN', 'OPS'],
    children: [
      { path: '/catalog/categories', title: '分类管理', icon: 'mdi:shape-outline', roles: ['ADMIN', 'OPS'] },
      { path: '/catalog/brands', title: '品牌管理', icon: 'mdi:tag-outline', roles: ['ADMIN', 'OPS'] },
    ],
  },
  {
    path: '/system',
    title: '系统管理',
    icon: 'mdi:cog-outline',
    roles: ['ADMIN'],
    children: [
      { path: '/system/user', title: '用户管理', icon: 'mdi:account-multiple-outline', roles: ['ADMIN'] },
      { path: '/system/role', title: '角色管理', icon: 'mdi:shield-account-outline', roles: ['ADMIN'] },
      { path: '/system/menu', title: '菜单管理', icon: 'mdi:menu-open', roles: ['ADMIN'] },
      { path: '/system/user-roles', title: '用户角色', icon: 'mdi:account-cog-outline', roles: ['ADMIN'] },
    ],
  },
  {
    path: '/icons',
    title: '图标库',
    icon: 'mdi:emoticon-outline',
    roles: ['ADMIN', 'OPS'],
  },
  {
    path: '/images',
    title: '图库管理',
    icon: 'mdi:image-multiple-outline',
    roles: ['ADMIN', 'OPS'],
  },
  {
    path: '/demo',
    title: '示例页',
    icon: 'mdi:flask-outline',
    roles: ['ADMIN'],
    children: [
      { path: '/demo/table', title: '表格示例', icon: 'mdi:table', roles: ['ADMIN'] },
      { path: '/demo/form', title: '基础表单', icon: 'mdi:form-select', roles: ['ADMIN'] },
      { path: '/demo/advanced-form', title: '高级组件示例', icon: 'mdi:form-dropdown', roles: ['ADMIN'] },
    ],
  },
]

/**
 * 按角色过滤菜单。
 * - 节点自身角色未命中 → 整枝丢弃；
 * - 有子节点的节点，若所有子节点都被过滤掉 → 该父节点一并丢弃（避免出现点不开的空目录）。
 */
export function filterMenuByRoles(
  nodes: readonly AdminMenuNode[],
  roles: readonly AppRole[],
): AdminMenuNode[] {
  const result: AdminMenuNode[] = []

  for (const node of nodes) {
    if (!hasAnyAdminRole(roles, node.roles)) continue

    if (node.children && node.children.length > 0) {
      const children = filterMenuByRoles(node.children, roles)
      if (children.length === 0) continue
      result.push({ ...node, children })
    } else {
      result.push({ ...node })
    }
  }

  return result
}

/** 转成布局组件使用的 `NavMenuItem`（做角色过滤之后调用） */
export function toNavMenuItems(nodes: readonly AdminMenuNode[]): NavMenuItem[] {
  return nodes.map((node) => ({
    path: node.path,
    title: node.title,
    icon: node.icon,
    children: node.children && node.children.length > 0 ? toNavMenuItems(node.children) : undefined,
  }))
}
