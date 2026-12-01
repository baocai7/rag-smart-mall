import type { RouteRecordRaw } from 'vue-router'
import PortalShell from '@/layouts/PortalShell.vue'
import AuthLayout from '@/layouts/AuthLayout.vue'
import { RouteName } from '@/constants/route-names'
import { adminRoutes } from './admin-routes'

/** 前台路由按壳层组织并懒加载业务页；父级 requiresAuth 会参与子路由合并，购物车页本身允许游客进入。 */
export const portalRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    component: AuthLayout,
    children: [
      {
        path: '',
        name: RouteName.Login,
        component: () => import('@/modules/auth/LoginPage.vue'),
        meta: {
          title: '登录 · 智购',
          pageId: 'A01',
          pageTitle: '登录',
          prototypeFile: 'login.html',
          authCaption: '登录后可同步购物车、查看订单、使用完整 AI 功能',
        },
      },
    ],
  },
  {
    path: '/register',
    component: AuthLayout,
    children: [
      {
        path: '',
        name: RouteName.Register,
        component: () => import('@/modules/auth/RegisterPage.vue'),
        meta: {
          title: '注册 · 智购',
          pageId: 'A02',
          pageTitle: '注册',
          prototypeFile: 'register.html',
          authCaption: '注册即同意《用户协议》与《隐私政策》',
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
        name: RouteName.Home,
        component: () => import('@/modules/catalog/HomePage.vue'),
        meta: { title: '智购商店 · AI 智能购物商城', pageId: 'C01', pageTitle: '商店', prototypeFile: 'index.html' },
      },
      {
        path: 'category',
        name: RouteName.Category,
        component: () => import('@/modules/catalog/CategoryPage.vue'),
        meta: { title: '分类 · 智购', pageId: 'C02', pageTitle: '分类', prototypeFile: 'category.html' },
      },
      {
        path: 'search',
        name: RouteName.Search,
        component: () => import('@/modules/catalog/SearchPage.vue'),
        meta: { title: '搜索 · 智购', pageId: 'C03', pageTitle: '搜索', prototypeFile: 'search.html' },
      },
      {
        path: 'product/:id',
        name: RouteName.ProductDetail,
        component: () => import('@/modules/catalog/ProductDetailPage.vue'),
        meta: { title: '商品详情 · 智购', pageId: 'C04', pageTitle: '商品详情', prototypeFile: 'product.html' },
      },
      {
        path: 'cart',
        name: RouteName.Cart,
        component: () => import('@/modules/cart/CartPage.vue'),
        meta: { title: '购物车 · 智购', pageId: 'C05', pageTitle: '购物车', prototypeFile: 'cart.html' },
      },
      {
        path: 'checkout',
        name: RouteName.Checkout,
        component: () => import('@/modules/cart/CheckoutPage.vue'),
        meta: { title: '结算 · 智购', pageId: 'C06', pageTitle: '结算', prototypeFile: 'checkout.html', requiresAuth: true },
      },
      {
        path: 'pay-result/:id',
        name: RouteName.PayResult,
        component: () => import('@/modules/order/PayResultPage.vue'),
        meta: { title: '支付结果 · 智购', pageId: 'C07', pageTitle: '支付结果', prototypeFile: 'pay-result.html', requiresAuth: true },
      },
      {
        path: 'orders/:id/after-sale',
        name: RouteName.AfterSale,
        component: () => import('@/modules/order/AfterSalePage.vue'),
        meta: { title: '申请售后 · 智购', pageId: 'C10', pageTitle: '申请售后', prototypeFile: 'after-sale.html', requiresAuth: true },
      },
      {
        path: 'orders/:id',
        name: RouteName.OrderDetail,
        component: () => import('@/modules/order/OrderDetailPage.vue'),
        meta: { title: '订单详情 · 智购', pageId: 'C09', pageTitle: '订单详情', prototypeFile: 'order-detail.html', requiresAuth: true },
      },
      {
        path: 'assistant',
        name: RouteName.Assistant,
        component: () => import('@/modules/common/AssistantPage.vue'),
        meta: { title: 'AI 助手 · 智购', pageId: 'C11', pageTitle: 'AI 导购', prototypeFile: 'assistant.html' },
      },
    ],
  },
  {
    path: '/account',
    component: () => import('@/layouts/AccountShell.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        name: RouteName.Account,
        component: () => import('@/modules/account/AccountPage.vue'),
        meta: { title: '个人中心 · 智购', pageId: 'C13', pageTitle: '个人中心', prototypeFile: 'account.html', requiresAuth: true },
      },
      {
        path: 'addresses',
        name: RouteName.Addresses,
        component: () => import('@/modules/account/AddressPage.vue'),
        meta: { title: '收货地址 · 智购', pageId: 'C14', pageTitle: '收货地址', prototypeFile: 'addresses.html', requiresAuth: true },
      },
      {
        path: 'sessions',
        name: RouteName.Sessions,
        component: () => import('@/modules/account/SessionsPage.vue'),
        meta: { title: '会话历史 · 智购', pageId: 'C15', pageTitle: 'AI 会话记录', prototypeFile: 'sessions.html', requiresAuth: true },
      },
      {
        path: 'privacy',
        name: RouteName.Privacy,
        component: () => import('@/modules/account/PrivacyPage.vue'),
        meta: { title: '账号与隐私 · 智购', pageId: 'C16', pageTitle: '账号与隐私', prototypeFile: 'privacy.html', requiresAuth: true },
      },
    ],
  },
  {
    path: '/orders',
    component: () => import('@/layouts/AccountShell.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        name: RouteName.Orders,
        component: () => import('@/modules/order/OrderListPage.vue'),
        meta: { title: '我的订单 · 智购', pageId: 'C08', pageTitle: '我的订单', prototypeFile: 'orders.html', requiresAuth: true },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    component: PortalShell,
    children: [
      {
        path: '',
        name: RouteName.NotFound,
        component: () => import('@/modules/common/NotFoundPage.vue'),
        meta: { title: '404 · 智购', pageId: '404' },
      },
    ],
  },
]

// 与商城保留的管理端路由合并，通配 404 仍由 Router 的匹配优先级处理。
export const routes: RouteRecordRaw[] = [...portalRoutes, ...adminRoutes]
