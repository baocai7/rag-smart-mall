<!--
  个人中心布局壳组件
  提供个人中心页面的公共头部、面包屑导航、左侧账户中心/设置菜单栏、主内容视图出口及极简页脚
-->
<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import PortalHeader from '@/components/layout/PortalHeader.vue'
import PortalFooter from '@/components/layout/PortalFooter.vue'
import { runtimeConfig } from '@/app/runtime-config'
import { RouteName } from '@/constants/route-names'

/** 个人中心侧边栏导航项配置类型 */
type CenterNavItem = {
  /** 目标路由路径 */
  to: string
  /** 导航项显示标题 */
  title: string
  /** 是否要求精确匹配路径 */
  exact?: boolean
  /** 用于列表渲染的唯一标识 */
  key?: string
  /** 自定义激活状态匹配函数 */
  match?: () => boolean
}

const route = useRoute()

/** 是否启用真实订单接口（决定是否隐藏模拟模式下的独立售后入口） */
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)

/**
 * 根据当前路由名称与查询参数动态生成顶部面包屑导航列表
 */
const crumbs = computed(() => {
  if (route.name === RouteName.Addresses) {
    return [
      { to: '/', title: '首页' },
      { to: '/account', title: '个人中心' },
      { title: '收货地址' },
    ]
  }
  if (route.name === RouteName.Sessions) {
    return [
      { to: '/', title: '首页' },
      { to: '/account', title: '个人中心' },
      { title: 'AI 会话记录' },
    ]
  }
  if (route.name === RouteName.Privacy) {
    return [
      { to: '/', title: '首页' },
      { to: '/account', title: '个人中心' },
      { title: '账号与隐私' },
    ]
  }
  if (route.name === RouteName.Orders) {
    return [
      { to: '/', title: '首页' },
      { to: '/account', title: '个人中心' },
      { title: route.query.status === 'AFTER_SALE' ? '退款与售后' : '我的订单' },
    ]
  }
  return [
    { to: '/', title: '首页' },
    { title: '个人中心' },
  ]
})

/**
 * 计算左侧“账户中心”主导航菜单列表
 * 在非真实订单 API 模式下额外展示“退款与售后”快捷入口
 */
const centerNav = computed((): CenterNavItem[] => {
  const items: CenterNavItem[] = [
    { to: '/account', title: '账户首页', exact: true },
    {
      to: '/orders',
      title: '我的订单',
      match: () =>
        (route.path === '/orders' && route.query.status !== 'AFTER_SALE') ||
        /^\/orders\/[^/]+$/.test(route.path),
    },
    { to: '/account/addresses', title: '收货地址' },
    { to: '/account/sessions', title: 'AI 会话记录' },
  ]
  if (!realOrder.value) {
    items.push({
      to: '/orders?status=AFTER_SALE',
      title: '退款与售后',
      key: 'after-sale',
      match: () => route.path === '/orders' && route.query.status === 'AFTER_SALE',
    })
  }
  return items
})

/** 左侧“账户设置”分组静态导航项 */
const settingsNav = [
  { to: '/account/privacy?section=profile', title: '个人资料', section: 'profile' },
  { to: '/account/privacy', title: '账号与安全', section: 'security' },
  { to: '/account/privacy?section=privacy', title: '隐私设置', section: 'privacy' },
]

/**
 * 判断“账户中心”导航项当前是否处于激活状态
 * @param item 导航项配置对象
 * @returns 是否高亮激活
 */
function isActive(item: CenterNavItem) {
  if (item.match) return item.match()
  if (item.exact) return route.path === item.to
  return route.path.startsWith(item.to)
}

/**
 * 判断“账户设置”导航项当前是否处于激活状态
 * 根据 `/account/privacy` 路由的 `section` 查询参数进行匹配，默认匹配 `'security'`
 * @param item 设置导航项对象
 * @returns 是否高亮激活
 */
function isSettingActive(item: (typeof settingsNav)[number]) {
  if (route.path !== '/account/privacy') return false
  const section = String(route.query.section || 'security')
  return section === item.section
}
</script>

<template>
  <div class="account-shell">
    <a class="skip-link" href="#account-content">跳到账户内容</a>
    <PortalHeader />
    <div class="account-page">
      <div class="wrap account-breadcrumb">
        <template v-for="(crumb, index) in crumbs" :key="crumb.title">
          <RouterLink v-if="crumb.to" :to="crumb.to">{{ crumb.title }}</RouterLink>
          <strong v-else>{{ crumb.title }}</strong>
          <span v-if="index < crumbs.length - 1">/</span>
        </template>
      </div>
      <div class="wrap account-layout">
        <aside class="account-sidebar">
          <p class="account-nav__label">账户中心</p>
          <nav class="account-nav" aria-label="账户导航">
            <RouterLink
              v-for="item in centerNav"
              :key="item.key ?? item.to + item.title"
              :to="item.to"
              custom
              v-slot="{ href, navigate }"
            >
              <a
                :href="href"
                :class="{ active: isActive(item) }"
                :aria-current="isActive(item) ? 'page' : undefined"
                @click="navigate"
              >
                {{ item.title }}
              </a>
            </RouterLink>
          </nav>
          <p class="account-nav__label">账户设置</p>
          <nav class="account-nav" aria-label="账户设置">
            <RouterLink
              v-for="item in settingsNav"
              :key="item.title"
              :to="item.to"
              custom
              v-slot="{ href, navigate }"
            >
              <a
                :href="href"
                :class="{ active: isSettingActive(item) }"
                :aria-current="isSettingActive(item) ? 'page' : undefined"
                @click="navigate"
              >
                {{ item.title }}
              </a>
            </RouterLink>
          </nav>
        </aside>
        <main id="account-content" class="account-main">
          <RouterView />
        </main>
      </div>
    </div>
    <PortalFooter variant="minimal" />
  </div>
</template>

<style scoped>
.account-shell {
  min-height: 100svh;
  display: flex;
  flex-direction: column;
  background: #f5f5f7;
}
</style>
