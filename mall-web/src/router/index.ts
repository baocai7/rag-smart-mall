import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import PortalShell from '@/layouts/PortalShell.vue'
import AuthLayout from '@/layouts/AuthLayout.vue'
import { useAuthStore } from '@/stores/auth'
import type { AdminRole } from '@/types/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    pageId?: string
    pageTitle?: string
    requiresAuth?: boolean
    requiresAdminAuth?: boolean
    roles?: AdminRole[]
  }
}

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

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/login',
      component: AuthLayout,
      children: [
        {
          path: '',
          name: 'login',
          component: () => import('@/modules/auth/LoginPage.vue'),
          meta: { title: '登录 · 智购', pageId: 'A01' },
        },
      ],
    },
    {
      path: '/register',
      component: AuthLayout,
      children: [
        {
          path: '',
          name: 'register',
          component: () => import('@/modules/auth/RegisterPage.vue'),
          meta: { title: '注册 · 智购', pageId: 'A02' },
        },
      ],
    },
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
          meta: {
            title: '分类品牌 · 运营台',
            pageId: 'B02',
            pageTitle: '分类品牌',
            roles: ['ADMIN', 'OPS'],
          },
        },
        {
          path: 'catalog/products',
          name: 'admin-products',
          component: () => import('@/modules/admin/AdminProductListPage.vue'),
          meta: {
            title: '商品列表 · 运营台',
            pageId: 'B03',
            pageTitle: '商品列表',
            roles: ['ADMIN', 'OPS'],
          },
        },
        {
          path: 'catalog/products/:id/edit',
          name: 'admin-product-edit',
          component: () => import('@/modules/admin/ProductEditPage.vue'),
          meta: {
            title: '商品编辑 · 运营台',
            pageId: 'B04',
            pageTitle: '商品编辑',
            roles: ['ADMIN', 'OPS'],
          },
        },
        {
          path: 'catalog/sync',
          name: 'admin-sync',
          component: () => import('@/modules/admin/IndexSyncPage.vue'),
          meta: {
            title: '索引同步 · 运营台',
            pageId: 'B05',
            pageTitle: '索引同步',
            roles: ['ADMIN', 'OPS'],
          },
        },
        {
          path: 'knowledge/sources',
          name: 'admin-knowledge',
          component: () => import('@/modules/admin/KnowledgeSourceListPage.vue'),
          meta: {
            title: '知识列表 · 运营台',
            pageId: 'B06',
            pageTitle: '知识列表',
            roles: ['ADMIN', 'OPS', 'CS'],
          },
        },
        {
          path: 'knowledge/jobs/:jobId',
          name: 'admin-knowledge-job-detail',
          component: () => import('@/modules/admin/KnowledgeJobDetailPage.vue'),
          meta: {
            title: '任务详情 · 运营台',
            pageId: 'B07',
            pageTitle: '任务详情',
            roles: ['ADMIN', 'OPS', 'CS'],
          },
        },
        {
          path: 'knowledge/jobs',
          name: 'admin-knowledge-jobs',
          component: () => import('@/modules/admin/KnowledgeJobListPage.vue'),
          meta: {
            title: '解析任务 · 运营台',
            pageId: 'B07',
            pageTitle: '解析任务',
            roles: ['ADMIN', 'OPS', 'CS'],
          },
        },
        {
          path: 'fulfillment/queue',
          name: 'admin-fulfill-queue',
          component: () => import('@/modules/admin/FulfillmentQueuePage.vue'),
          meta: {
            title: '待履约队列 · 运营台',
            pageId: 'B09',
            pageTitle: '待履约队列',
            roles: ['ADMIN', 'WAREHOUSE'],
          },
        },
        {
          path: 'fulfillment/inventory',
          name: 'admin-inventory',
          component: () => import('@/modules/admin/InventoryPage.vue'),
          meta: {
            title: '库存盘点 · 运营台',
            pageId: 'B11',
            pageTitle: '库存盘点',
            roles: ['ADMIN', 'WAREHOUSE'],
          },
        },
        adminPlaceholder('fulfillment/exceptions', 'admin-exceptions', '异常订单', 'B12', ['ADMIN', 'WAREHOUSE', 'CS']),
        {
          path: 'support/inbox',
          name: 'admin-inbox',
          component: () => import('@/modules/admin/SupportInboxPage.vue'),
          meta: {
            title: '咨询队列 · 运营台',
            pageId: 'B14',
            pageTitle: '咨询队列',
            roles: ['ADMIN', 'CS'],
          },
        },
        {
          path: 'support/faq',
          name: 'admin-faq',
          component: () => import('@/modules/admin/FaqManagePage.vue'),
          meta: {
            title: 'FAQ 管理 · 运营台',
            pageId: 'B16',
            pageTitle: 'FAQ 管理',
            roles: ['ADMIN', 'CS'],
          },
        },
        adminPlaceholder('support/eval', 'admin-eval', '质量报表', 'B18', ['ADMIN', 'CS']),
        {
          path: 'platform/users',
          name: 'admin-users',
          component: () => import('@/modules/admin/UsersRbacPage.vue'),
          meta: {
            title: '用户权限 · 运营台',
            pageId: 'B20',
            pageTitle: '用户权限',
            roles: ['ADMIN'],
          },
        },
        {
          path: 'platform/config',
          name: 'admin-config',
          component: () => import('@/modules/admin/SystemConfigPage.vue'),
          meta: {
            title: '系统参数 · 运营台',
            pageId: 'B21',
            pageTitle: '系统参数',
            roles: ['ADMIN'],
          },
        },
        {
          path: 'platform/health',
          name: 'admin-health',
          component: () => import('@/modules/admin/HealthTasksPage.vue'),
          meta: {
            title: '健康与任务 · 运营台',
            pageId: 'B24',
            pageTitle: '健康与任务',
            roles: ['ADMIN'],
          },
        },
        {
          path: 'platform/audit',
          name: 'admin-audit',
          component: () => import('@/modules/admin/AuditLogPage.vue'),
          meta: {
            title: '审计日志 · 运营台',
            pageId: 'B25',
            pageTitle: '审计日志',
            roles: ['ADMIN'],
          },
        },
      ],
    },
    {
      path: '/',
      component: PortalShell,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('@/modules/catalog/HomePage.vue'),
          meta: { title: '首页 · 智购', pageId: 'C01' },
        },
        {
          path: 'category',
          name: 'category',
          component: () => import('@/modules/catalog/CategoryPage.vue'),
          meta: { title: '分类 · 智购', pageId: 'C02' },
        },
        {
          path: 'search',
          name: 'search',
          component: () => import('@/modules/catalog/SearchPage.vue'),
          meta: { title: '搜索 · 智购', pageId: 'C03' },
        },
        {
          path: 'product/:id',
          name: 'product-detail',
          component: () => import('@/modules/catalog/ProductDetailPage.vue'),
          meta: { title: '商品详情 · 智购', pageId: 'C04' },
        },
        {
          path: 'cart',
          name: 'cart',
          component: () => import('@/modules/cart/CartPage.vue'),
          meta: { title: '购物车 · 智购', pageId: 'C05' },
        },
        {
          path: 'checkout',
          name: 'checkout',
          component: () => import('@/modules/cart/CheckoutPage.vue'),
          meta: { title: '结算 · 智购', pageId: 'C06', requiresAuth: true },
        },
        {
          path: 'pay-result/:id',
          name: 'pay-result',
          component: () => import('@/modules/order/PayResultPage.vue'),
          meta: { title: '支付结果 · 智购', pageId: 'C07', requiresAuth: true },
        },
        {
          path: 'orders',
          name: 'orders',
          component: () => import('@/modules/order/OrderListPage.vue'),
          meta: { title: '我的订单 · 智购', pageId: 'C08', requiresAuth: true },
        },
        {
          path: 'orders/:id',
          name: 'order-detail',
          component: () => import('@/modules/order/OrderDetailPage.vue'),
          meta: { title: '订单详情 · 智购', pageId: 'C09', requiresAuth: true },
        },
        {
          path: 'orders/:id/after-sale',
          name: 'after-sale',
          component: () => import('@/modules/order/AfterSalePage.vue'),
          meta: { title: '申请售后 · 智购', pageId: 'C10', requiresAuth: true },
        },
        {
          path: 'assistant',
          name: 'assistant',
          component: () => import('@/modules/common/AssistantPage.vue'),
          meta: { title: 'AI 助手 · 智购', pageId: 'C11' },
        },
        {
          path: 'account',
          name: 'account',
          component: () => import('@/modules/account/AccountPage.vue'),
          meta: { title: '个人中心 · 智购', pageId: 'C13', requiresAuth: true },
        },
        {
          path: 'account/addresses',
          name: 'addresses',
          component: () => import('@/modules/account/AddressPage.vue'),
          meta: { title: '收货地址 · 智购', pageId: 'C14', requiresAuth: true },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/modules/common/PlaceholderPage.vue'),
      props: {
        title: '页面不存在',
        pageId: '404',
        description: '请通过顶栏返回首页，避免停留在死胡同。',
      },
      meta: { title: '404 · 智购' },
    },
  ],
})

function isSafeReturnUrl(url: unknown, prefix?: string) {
  if (typeof url !== 'string' || !url.startsWith('/') || url.startsWith('//')) return false
  if (prefix && !url.startsWith(prefix)) return false
  return true
}

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return {
      path: '/login',
      query: { returnUrl: to.fullPath },
    }
  }

  if (to.path.startsWith('/admin') && to.name !== 'admin-login') {
    if (!auth.isAdminLoggedIn) {
      return {
        path: '/admin/login',
        query: { returnUrl: to.fullPath },
      }
    }
    const roles = to.meta.roles
    if (roles?.length && !auth.hasAdminRole(...roles)) {
      return { path: '/admin' }
    }
  }

  if ((to.name === 'login' || to.name === 'register') && auth.isLoggedIn) {
    const ret = to.query.returnUrl
    return isSafeReturnUrl(ret) ? String(ret) : '/'
  }

  if (to.name === 'admin-login' && auth.isAdminLoggedIn) {
    const ret = to.query.returnUrl
    return isSafeReturnUrl(ret, '/admin') ? String(ret) : '/admin'
  }

  return true
})

router.afterEach((to) => {
  document.title = typeof to.meta.title === 'string' ? to.meta.title : '智购'
})

export default router
