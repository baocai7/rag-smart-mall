import type { RouteRecordRaw } from 'vue-router'
import type { AdminRole } from '@/types/auth'

/** 尚未实现的后台入口复用占位页；路由存在不表示对应后台操作已接入。 */
function adminPlaceholder(
  path: string,
  name: string,
  title: string,
  pageId: string,
  roles: AdminRole[],
  description?: string,
): RouteRecordRaw {
  return {
    path,
    name,
    component: () => import('@/modules/admin/AdminPlaceholderPage.vue'),
    props: { title, pageId, description },
    meta: { title: `${title} · 运营台`, pageId, pageTitle: title, roles },
  }
}

/** Leftover B-end routes still hosted in mall-web. Do not expand; admin-web owns B-end. */
export const adminRoutes: RouteRecordRaw[] = [
  {
    path: '/admin/login',
    name: 'admin-login',
    component: () => import('@/modules/admin/AdminLoginPage.vue'),
    meta: { title: '后台登录 · 智购运营台', pageId: 'B00' },
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminShell.vue'),
    meta: { requiresAdminAuth: true },
    children: [
      {
        path: '',
        name: 'admin-home',
        component: () => import('@/modules/admin/AdminDashboardPage.vue'),
        meta: {
          title: '工作台 · 运营台',
          pageId: 'B01',
          pageTitle: '工作台',
          roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'],
        },
      },
      {
        path: 'catalog/categories',
        name: 'admin-categories',
        component: () => import('@/modules/admin/CategoryBrandPage.vue'),
        meta: { title: '分类品牌 · 运营台', pageId: 'B02', pageTitle: '分类品牌', roles: ['ADMIN', 'OPS'] },
      },
      {
        path: 'catalog/products',
        name: 'admin-products',
        component: () => import('@/modules/admin/AdminProductListPage.vue'),
        meta: { title: '商品列表 · 运营台', pageId: 'B03', pageTitle: '商品列表', roles: ['ADMIN', 'OPS'] },
      },
      {
        path: 'catalog/products/:id/edit',
        name: 'admin-product-edit',
        component: () => import('@/modules/admin/ProductEditPage.vue'),
        meta: { title: '商品编辑 · 运营台', pageId: 'B04', pageTitle: '商品编辑', roles: ['ADMIN', 'OPS'] },
      },
      {
        path: 'catalog/sync',
        name: 'admin-sync',
        component: () => import('@/modules/admin/IndexSyncPage.vue'),
        meta: { title: '索引同步 · 运营台', pageId: 'B05', pageTitle: '索引同步', roles: ['ADMIN', 'OPS'] },
      },
      {
        path: 'knowledge/sources',
        name: 'admin-knowledge',
        component: () => import('@/modules/admin/KnowledgeSourceListPage.vue'),
        meta: { title: '知识列表 · 运营台', pageId: 'B06', pageTitle: '知识列表', roles: ['ADMIN', 'OPS', 'CS'] },
      },
      {
        path: 'knowledge/jobs/:jobId',
        name: 'admin-knowledge-job-detail',
        component: () => import('@/modules/admin/KnowledgeJobDetailPage.vue'),
        meta: { title: '任务详情 · 运营台', pageId: 'B07', pageTitle: '任务详情', roles: ['ADMIN', 'OPS', 'CS'] },
      },
      {
        path: 'knowledge/jobs',
        name: 'admin-knowledge-jobs',
        component: () => import('@/modules/admin/KnowledgeJobListPage.vue'),
        meta: { title: '解析任务 · 运营台', pageId: 'B07', pageTitle: '解析任务', roles: ['ADMIN', 'OPS', 'CS'] },
      },
      {
        path: 'fulfillment/queue',
        name: 'admin-fulfill-queue',
        component: () => import('@/modules/admin/FulfillmentQueuePage.vue'),
        meta: { title: '待履约队列 · 运营台', pageId: 'B09', pageTitle: '待履约队列', roles: ['ADMIN', 'WAREHOUSE'] },
      },
      {
        path: 'fulfillment/inventory',
        name: 'admin-inventory',
        component: () => import('@/modules/admin/InventoryPage.vue'),
        meta: { title: '库存盘点 · 运营台', pageId: 'B11', pageTitle: '库存盘点', roles: ['ADMIN', 'WAREHOUSE'] },
      },
      adminPlaceholder('fulfillment/exceptions', 'admin-exceptions', '异常订单', 'B12', ['ADMIN', 'WAREHOUSE', 'CS']),
      {
        path: 'support/inbox',
        name: 'admin-inbox',
        component: () => import('@/modules/admin/SupportInboxPage.vue'),
        meta: { title: '咨询队列 · 运营台', pageId: 'B14', pageTitle: '咨询队列', roles: ['ADMIN', 'CS'] },
      },
      {
        path: 'support/faq',
        name: 'admin-faq',
        component: () => import('@/modules/admin/FaqManagePage.vue'),
        meta: { title: 'FAQ 管理 · 运营台', pageId: 'B16', pageTitle: 'FAQ 管理', roles: ['ADMIN', 'CS'] },
      },
      adminPlaceholder('support/eval', 'admin-eval', '质量报表', 'B18', ['ADMIN', 'CS']),
      {
        path: 'platform/users',
        name: 'admin-users',
        component: () => import('@/modules/admin/UsersRbacPage.vue'),
        meta: { title: '用户权限 · 运营台', pageId: 'B20', pageTitle: '用户权限', roles: ['ADMIN'] },
      },
      {
        path: 'platform/config',
        name: 'admin-config',
        component: () => import('@/modules/admin/SystemConfigPage.vue'),
        meta: { title: '系统参数 · 运营台', pageId: 'B21', pageTitle: '系统参数', roles: ['ADMIN'] },
      },
      {
        path: 'platform/health',
        name: 'admin-health',
        component: () => import('@/modules/admin/HealthTasksPage.vue'),
        meta: { title: '健康与任务 · 运营台', pageId: 'B24', pageTitle: '健康与任务', roles: ['ADMIN'] },
      },
      {
        path: 'platform/audit',
        name: 'admin-audit',
        component: () => import('@/modules/admin/AuditLogPage.vue'),
        meta: { title: '审计日志 · 运营台', pageId: 'B25', pageTitle: '审计日志', roles: ['ADMIN'] },
      },
    ],
  },
]
