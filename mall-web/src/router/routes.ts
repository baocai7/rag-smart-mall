import type { RouteRecordRaw } from 'vue-router'
import PortalShell from '@/layouts/PortalShell.vue'
import AuthLayout from '@/layouts/AuthLayout.vue'
import FrameworkCanvas from '@/modules/common/FrameworkCanvas.vue'
import { RouteName } from '@/constants/route-names'
import { adminRoutes } from './admin-routes'

export const portalRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    component: AuthLayout,
    children: [
      {
        path: '',
        name: RouteName.Login,
        component: FrameworkCanvas,
        meta: { title: '登录 · 智购', pageId: 'A01', pageTitle: '登录', prototypeFile: 'login.html' },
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
        component: FrameworkCanvas,
        meta: { title: '注册 · 智购', pageId: 'A02', pageTitle: '注册', prototypeFile: 'register.html' },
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
        component: FrameworkCanvas,
        meta: { title: '智购商店 · AI 智能购物商城', pageId: 'C01', pageTitle: '商店', prototypeFile: 'index.html' },
      },
      {
        path: 'category',
        name: RouteName.Category,
        component: FrameworkCanvas,
        meta: { title: '分类 · 智购', pageId: 'C02', pageTitle: '分类', prototypeFile: 'category.html' },
      },
      {
        path: 'search',
        name: RouteName.Search,
        component: FrameworkCanvas,
        meta: { title: '搜索 · 智购', pageId: 'C03', pageTitle: '搜索', prototypeFile: 'search.html' },
      },
      {
        path: 'product/:id',
        name: RouteName.ProductDetail,
        component: FrameworkCanvas,
        meta: { title: '商品详情 · 智购', pageId: 'C04', pageTitle: '商品详情', prototypeFile: 'product.html' },
      },
      {
        path: 'cart',
        name: RouteName.Cart,
        component: FrameworkCanvas,
        meta: { title: '购物车 · 智购', pageId: 'C05', pageTitle: '购物车', prototypeFile: 'cart.html' },
      },
      {
        path: 'checkout',
        name: RouteName.Checkout,
        component: FrameworkCanvas,
        meta: { title: '结算 · 智购', pageId: 'C06', pageTitle: '结算', prototypeFile: 'checkout.html' },
      },
      {
        path: 'pay-result/:id',
        name: RouteName.PayResult,
        component: FrameworkCanvas,
        meta: { title: '支付结果 · 智购', pageId: 'C07', pageTitle: '支付结果', prototypeFile: 'pay-result.html' },
      },
      {
        path: 'orders',
        name: RouteName.Orders,
        component: FrameworkCanvas,
        meta: { title: '我的订单 · 智购', pageId: 'C08', pageTitle: '我的订单', prototypeFile: 'orders.html' },
      },
      {
        path: 'orders/:id',
        name: RouteName.OrderDetail,
        component: FrameworkCanvas,
        meta: { title: '订单详情 · 智购', pageId: 'C09', pageTitle: '订单详情', prototypeFile: 'order-detail.html' },
      },
      {
        path: 'orders/:id/after-sale',
        name: RouteName.AfterSale,
        component: FrameworkCanvas,
        meta: { title: '申请售后 · 智购', pageId: 'C10', pageTitle: '申请售后', prototypeFile: 'after-sale.html' },
      },
      {
        path: 'assistant',
        name: RouteName.Assistant,
        component: FrameworkCanvas,
        meta: { title: 'AI 助手 · 智购', pageId: 'C11', pageTitle: 'AI 导购', prototypeFile: 'assistant.html' },
      },
    ],
  },
  {
    path: '/account',
    component: () => import('@/layouts/AccountShell.vue'),
    children: [
      {
        path: '',
        name: RouteName.Account,
        component: FrameworkCanvas,
        meta: { title: '个人中心 · 智购', pageId: 'C13', pageTitle: '个人中心', prototypeFile: 'account.html' },
      },
      {
        path: 'addresses',
        name: RouteName.Addresses,
        component: FrameworkCanvas,
        meta: { title: '收货地址 · 智购', pageId: 'C14', pageTitle: '收货地址', prototypeFile: 'addresses.html' },
      },
      {
        path: 'sessions',
        name: RouteName.Sessions,
        component: FrameworkCanvas,
        meta: { title: '会话历史 · 智购', pageId: 'C15', pageTitle: 'AI 会话记录', prototypeFile: 'sessions.html' },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: RouteName.NotFound,
    component: () => import('@/modules/common/NotFoundPage.vue'),
    meta: { title: '404 · 智购', pageId: '404' },
  },
]

export const routes: RouteRecordRaw[] = [...portalRoutes, ...adminRoutes]
