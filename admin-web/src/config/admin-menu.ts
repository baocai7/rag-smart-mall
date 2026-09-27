import type { AdminRole, AppRole, MenuItem } from '@/types/auth'
import type { NavMenuItem } from '@/types/menu'
import { ADMIN_ROLES, hasAnyAdminRole } from '@/types/auth'

/** 本地菜单节点：在契约 `MenuItem` 基础上附加图标（后端暂不下发图标） */
export interface AdminMenuNode extends Omit<MenuItem, 'children'> {
  icon?: string
  children?: AdminMenuNode[]
}

/**
 * ⚠️ **角色码与权限码均取自后端实测（2026-09-24 联调）**，勿凭 PRD 代号臆造。
 *
 * 真实角色码（`sys_role` 表）：`CUSTOMER`（普通消费者）、`CUSTOMER_SERVICE`（客服 / 对话接管，R3）、
 * `PRODUCT_OPERATOR`（商品内容运营，R4）、`FULFILLMENT_OPERATOR`（仓储履约，R5）、`PLATFORM_ADMIN`（平台管理员，R6）。
 *
 * 真实权限码（`sys_permission`，共 33 个）含：`catalog:manage`、`catalog:read`、`rbac:manage`、
 * `user:manage`、`inventory:manage`、`fulfillment:manage`、`cs-conversation:takeover`、`faq:manage`、
 * `knowledge:manage`、`audit:read`、`config:manage`、`ai-quality:read`、`ai-trace:read`、`health:read`、
 * `promotion:manage` 等。权限与角色的实测映射：
 * - `PRODUCT_OPERATOR` 与 `PLATFORM_ADMIN` 拥有 `catalog:manage`（故商品与目录、图标库、图库管理对二者可见）；
 * - `PLATFORM_ADMIN` 另拥有 `rbac:manage` / `user:manage` 等全部管理权限（故系统管理仅其可见）。
 *
 * ⚠️ 管理端账号**可能同时带 `CUSTOMER`**，故一律用 `ADMIN_ROLES` 做 `some` 判定，绝不能用 `=== 'ADMIN'`。
 */

/** 4 个管理端角色（含 `CUSTOMER` 在内的 5 个真实码见 `ADMIN_ROLES`） */
const ALL_ADMIN_ROLES: AdminRole[] = [...ADMIN_ROLES]

/** `catalog:manage` 的持有者，与商品 / 目录类菜单口径一致 */
const CATALOG_ROLES: AdminRole[] = ['PRODUCT_OPERATOR', 'PLATFORM_ADMIN']

/** 仅平台管理员可见的系统管理类菜单 */
const SYSTEM_ROLES: AdminRole[] = ['PLATFORM_ADMIN']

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
    // 原型 admin/index.html 即「工作台」，首页与工作台是同一件事，故标题统一为「工作台」
    path: '/home',
    title: '工作台',
    icon: 'mdi:view-dashboard-outline',
    roles: ALL_ADMIN_ROLES,
  },
  {
    // 原型里没有独立的「分析/监控」页；这两条是框架自带路由，指向同一个占位组件，
    // 故归入「经营分析」分组以免与上面的「工作台」重名。是否保留待定。
    path: '/dashboard',
    title: '经营分析',
    icon: 'mdi:chart-box-outline',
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
    roles: CATALOG_ROLES,
    children: [
      { path: '/catalog/categories', title: '分类管理', icon: 'mdi:shape-outline', roles: CATALOG_ROLES },
      { path: '/catalog/brands', title: '品牌管理', icon: 'mdi:tag-outline', roles: CATALOG_ROLES },
      { path: '/catalog/attributes', title: '属性管理', icon: 'mdi:format-list-checks', roles: CATALOG_ROLES },
      // 原型 admin/products.html；详情页（/catalog/products/:id）从列表进入，不进菜单
      { path: '/catalog/products', title: '商品管理', icon: 'mdi:package-variant-closed', roles: CATALOG_ROLES },
    ],
  },
  {
    path: '/system',
    title: '系统管理',
    icon: 'mdi:cog-outline',
    roles: SYSTEM_ROLES,
    children: [
      { path: '/system/user', title: '用户管理', icon: 'mdi:account-multiple-outline', roles: SYSTEM_ROLES },
      { path: '/system/role', title: '角色管理', icon: 'mdi:shield-account-outline', roles: SYSTEM_ROLES },
      { path: '/system/menu', title: '菜单管理', icon: 'mdi:menu-open', roles: SYSTEM_ROLES },
      { path: '/system/user-roles', title: '用户角色', icon: 'mdi:account-cog-outline', roles: SYSTEM_ROLES },
    ],
  },
  {
    path: '/icons',
    title: '图标库',
    icon: 'mdi:emoticon-outline',
    roles: CATALOG_ROLES,
  },
  {
    path: '/images',
    title: '图库管理',
    icon: 'mdi:image-multiple-outline',
    roles: CATALOG_ROLES,
  },
  {
    path: '/demo',
    title: '示例页',
    icon: 'mdi:flask-outline',
    roles: SYSTEM_ROLES,
    children: [
      { path: '/demo/table', title: '表格示例', icon: 'mdi:table', roles: SYSTEM_ROLES },
      { path: '/demo/form', title: '基础表单', icon: 'mdi:form-select', roles: SYSTEM_ROLES },
      { path: '/demo/advanced-form', title: '高级组件示例', icon: 'mdi:form-dropdown', roles: SYSTEM_ROLES },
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
