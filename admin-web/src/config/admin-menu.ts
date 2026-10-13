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
 * `knowledge:manage`、`index-job:manage`、`audit:read`、`config:manage`、`ai-quality:read`、`ai-trace:read`、
 * `health:read`、`promotion:manage` 等。权限与角色的实测映射：
 * - `PRODUCT_OPERATOR` 与 `PLATFORM_ADMIN` 拥有 `catalog:manage` / `index-job:manage`（商品与目录、索引同步）；
 * - `PLATFORM_ADMIN` 另拥有 `rbac:manage` / `user:manage` 等全部管理权限（故系统管理仅其可见）。
 *
 * ⚠️ 管理端账号**可能同时带 `CUSTOMER`**，故一律用 `ADMIN_ROLES` 做 `some` 判定，绝不能用 `=== 'ADMIN'`。
 */

/** 4 个管理端角色（含 `CUSTOMER` 在内的 5 个真实码见 `ADMIN_ROLES`） */
const ALL_ADMIN_ROLES: AdminRole[] = [...ADMIN_ROLES]

/** `catalog:manage` 的持有者，与商品 / 目录类菜单口径一致 */
const CATALOG_ROLES: AdminRole[] = ['PRODUCT_OPERATOR', 'PLATFORM_ADMIN']

/** 仅平台管理员可见的系统管理 / 平台治理类菜单 */
const SYSTEM_ROLES: AdminRole[] = ['PLATFORM_ADMIN']

/** 知识库：知识内容的维护者（商品内容运营）+ 平台管理员 */
const KNOWLEDGE_ROLES: AdminRole[] = ['PRODUCT_OPERATOR', 'PLATFORM_ADMIN']

/** 订单履约：仓储履约 + 平台管理员 */
const FULFILLMENT_ROLES: AdminRole[] = ['FULFILLMENT_OPERATOR', 'PLATFORM_ADMIN']

/** 客服与质量：客服（对话接管）+ 平台管理员 */
const CS_ROLES: AdminRole[] = ['CUSTOMER_SERVICE', 'PLATFORM_ADMIN']

/**
 * 管理端菜单树（本地配置 + 按角色过滤）
 *
 * ✅ **已按 UI 原型 IA 补齐（2026-09-27）**：分组与文案照抄
 * `mall-ui-prototype/assets/js/admin-shell.js` 的 `MENU` 定义（唯一真源）；
 * 原型中**已有真实页**的项接真实路由，**后端尚未开放**的项接共享占位页
 * `@/views/common/ModulePlaceholder.vue`（靠 meta 显示模块名与对应原型文件）。
 *
 * 设计说明：
 * - 与 C 端 `mall-web/src/config/admin-menu.ts` 采用同一套做法：**菜单在前端配置，按 `/auth/me` 返回的角色过滤**。
 *   这样后端只需提供用户与角色，不必再下发菜单树。
 * - 路径与 `router/routes.ts` 现有路由**逐一对应**，保证菜单点开不 404。
 * - 与原型 IA 的有意差异：
 *   1. 原型的 `分类 / 品牌 / 属性`（单页 `catalog.html`）已拆为 admin-web 的三个独立真实页
 *      `分类管理` / `品牌管理` / `属性管理`，故这里放 3 个独立项，不保留合并项；
 *   2. 原型的 `商品编辑`（`product-edit.html`）需要商品 id 参数，无法作为静态菜单项，故不进菜单
 *      （由「商品管理」列表页进入 `/catalog/products/:productId`，该页当前为只读详情）；
 *   3. 原型的 `用户与角色`（`users.html`）接 admin-web 已有真实页 `/system/user-roles`，
 *      与「系统管理 → 用户角色」指向同一路由（重叠入口，是否合并待与业务确认）；
 *   4. 框架自带的「经营分析 / 系统管理 / 图标库 / 图库管理 / 示例页」原型里没有，
 *      为不挤占原型的业务分组，统一下移到「平台治理」之后。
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
    // 原型分组「商品与目录」
    path: '/catalog',
    title: '商品与目录',
    icon: 'mdi:shape-outline',
    roles: CATALOG_ROLES,
    children: [
      // 原型的 `分类 / 品牌 / 属性`（catalog.html）在 admin-web 已拆为三个独立真实页
      { path: '/catalog/categories', title: '分类管理', icon: 'mdi:shape-outline', roles: CATALOG_ROLES },
      { path: '/catalog/brands', title: '品牌管理', icon: 'mdi:tag-outline', roles: CATALOG_ROLES },
      { path: '/catalog/attributes', title: '属性管理', icon: 'mdi:format-list-checks', roles: CATALOG_ROLES },
      // 原型 admin/products.html（商品列表）；详情页（/catalog/products/:id）从列表进入，不进菜单
      { path: '/catalog/products', title: '商品管理', icon: 'mdi:package-variant-closed', roles: CATALOG_ROLES },
      // 原型 admin/index-sync.html；已接 /admin/catalog/index-jobs（index-job:manage）
      { path: '/index-sync', title: '索引同步', icon: 'mdi:database-sync-outline', roles: CATALOG_ROLES },
    ],
  },
  {
    // 原型分组「知识库」；来源/版本/任务已接；创建源与发布回滚仍未开放
    path: '/knowledge',
    title: '知识库',
    icon: 'mdi:book-open-variant',
    roles: KNOWLEDGE_ROLES,
    children: [
      { path: '/knowledge/sources', title: '知识来源', icon: 'mdi:book-open-page-variant-outline', roles: KNOWLEDGE_ROLES },
      { path: '/knowledge/jobs', title: '上传解析任务', icon: 'mdi:file-upload-outline', roles: KNOWLEDGE_ROLES },
      { path: '/knowledge/versions', title: '版本与回滚', icon: 'mdi:history', roles: KNOWLEDGE_ROLES },
    ],
  },
  {
    // 原型分组「订单履约」；队列/发货/库存已接 Day28–30；异常/退货仍占位
    path: '/fulfillment',
    title: '订单履约',
    icon: 'mdi:truck-delivery-outline',
    roles: FULFILLMENT_ROLES,
    children: [
      { path: '/fulfillment/queue', title: '待履约队列', icon: 'mdi:clipboard-list-outline', roles: FULFILLMENT_ROLES },
      { path: '/fulfillment/shipping', title: '发货 / 物流', icon: 'mdi:truck-outline', roles: FULFILLMENT_ROLES },
      { path: '/fulfillment/inventory', title: '库存盘点调整', icon: 'mdi:warehouse', roles: FULFILLMENT_ROLES },
      { path: '/fulfillment/exceptions', title: '异常订单', icon: 'mdi:alert-circle-outline', roles: FULFILLMENT_ROLES },
      { path: '/fulfillment/returns', title: '退货入库', icon: 'mdi:package-variant', roles: FULFILLMENT_ROLES },
    ],
  },
  {
    // 原型分组「客服与质量」；后端暂无对应接口 → 六项均为占位页
    path: '/cs',
    title: '客服与质量',
    icon: 'mdi:headset',
    roles: CS_ROLES,
    children: [
      { path: '/cs/inbox', title: '咨询队列', icon: 'mdi:message-text-outline', roles: CS_ROLES },
      { path: '/cs/takeover', title: '会话接管台', icon: 'mdi:phone-in-talk-outline', roles: CS_ROLES },
      { path: '/cs/faq', title: 'FAQ 管理', icon: 'mdi:frequently-asked-questions', roles: CS_ROLES },
      { path: '/cs/feedback', title: '反馈标注', icon: 'mdi:comment-quote-outline', roles: CS_ROLES },
      { path: '/cs/quality', title: 'RAG 质量报表', icon: 'mdi:chart-timeline-variant', roles: CS_ROLES },
      { path: '/cs/golden-set', title: '黄金问题集', icon: 'mdi:star-check-outline', roles: CS_ROLES },
    ],
  },
  {
    // 原型分组「平台治理」
    path: '/governance',
    title: '平台治理',
    icon: 'mdi:shield-crown-outline',
    roles: SYSTEM_ROLES,
    children: [
      // 原型 admin/users.html；接 admin-web 已有真实页 `/system/user-roles`（与「系统管理 → 用户角色」重叠，待确认合并）
      { path: '/system/user-roles', title: '用户与角色', icon: 'mdi:account-cog-outline', roles: SYSTEM_ROLES },
      // settings/health/audit/analytics：ModulePlaceholder；models/mcp：Day60 设计骨架（无假数据）
      { path: '/governance/settings', title: '系统参数', icon: 'mdi:tune-variant', roles: SYSTEM_ROLES },
      { path: '/governance/models', title: '模型 / Prompt', icon: 'mdi:robot-outline', roles: SYSTEM_ROLES },
      { path: '/governance/mcp', title: 'MCP 工具策略', icon: 'mdi:connection', roles: SYSTEM_ROLES },
      { path: '/governance/health', title: '健康与任务', icon: 'mdi:heart-pulse', roles: SYSTEM_ROLES },
      { path: '/governance/audit', title: '审计日志', icon: 'mdi:file-document-outline', roles: SYSTEM_ROLES },
      { path: '/governance/analytics', title: '搜索分析', icon: 'mdi:magnify-scan', roles: SYSTEM_ROLES },
    ],
  },
  // ===== 以下为框架自带项（原型 IA 中没有），统一置于原型业务分组之后 =====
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
