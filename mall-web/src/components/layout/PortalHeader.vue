<script setup lang="ts">
/** 商城顶部导航与移动菜单；分类来自目录接口，购物车数量与账号展示分别由对应 store 提供。 */
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { fetchCategoryTree } from '@/api/domains/catalog/catalog.api'
import { sceneForCategoryId } from '@/constants/catalog-media'
import { useAuthStore } from '@/stores/auth'
import { useCartBadgeStore } from '@/stores/cartBadge'
import type { CategoryNode } from '@/types/catalog'

const brandMark = '/branding/zhigou-selection-loop-v1.svg'

const route = useRoute()
const auth = useAuthStore()
const cartBadge = useCartBadgeStore()
const menuOpen = ref(false)
const categories = ref<CategoryNode[]>([])

/** 首次挂载加载分类，失败或空列表时保留静态场景入口；不在此处重试。 */
onMounted(async () => {
  try {
    const nodes = await fetchCategoryTree()
    if (nodes && nodes.length > 0) {
      categories.value = nodes
    }
  } catch {
    // 降级使用静态场景
  }
})

function categorySceneActive(scene: string) {
  if (route.path !== '/category') return false
  if (route.query.scene === scene) return true
  const categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : ''
  return sceneForCategoryId(categoryId) === scene
}

function isCategoryActive(catId: string) {
  if (route.path !== '/category') return false
  return route.query.categoryId === catId
}

interface NavLinkItem {
  to: string | { path: string; query?: Record<string, string> }
  label: string
  match: () => boolean
}

const links = computed<NavLinkItem[]>(() => {
  const baseLinks: NavLinkItem[] = [
    { to: '/', label: '商店', match: () => route.path === '/' },
  ]

  if (categories.value.length > 0) {
    // 优先展示目录接口返回的前 5 个一级分类；该接口的数据来源由当前接入模式决定。
    const categoryLinks: NavLinkItem[] = categories.value.slice(0, 5).map((node) => ({
      to: `/category?categoryId=${node.id}`,
      label: node.name,
      match: () => isCategoryActive(node.id),
    }))
    baseLinks.push(...categoryLinks)
  } else {
    // 兜底静态场景分类
    baseLinks.push(
      { to: '/category?scene=audio', label: '影音', match: () => categorySceneActive('audio') },
      { to: '/category?scene=office', label: '办公', match: () => categorySceneActive('office') },
      { to: '/category?scene=home', label: '智能家居', match: () => categorySceneActive('home') },
      { to: '/category?scene=wear', label: '穿戴', match: () => categorySceneActive('wear') },
    )
  }

  baseLinks.push(
    { to: '/assistant', label: 'AI 导购', match: () => route.path.startsWith('/assistant') },
    { to: '/orders', label: '订单', match: () => route.path.startsWith('/orders') },
  )

  return baseLinks
})

const cartLabel = computed(() =>
  cartBadge.count ? `购物车，${cartBadge.count} 件商品` : '购物车',
)

const accountTo = computed(() =>
  auth.isLoggedIn ? '/account' : { path: '/login', query: { returnUrl: route.fullPath } },
)

const isCheckout = computed(() => route.path === '/checkout')
const isPayResult = computed(() => route.path.startsWith('/pay-result/'))
const isAfterSale = computed(() => /^\/orders\/[^/]+\/after-sale$/.test(route.path))
const isCompactHeader = computed(() => isCheckout.value || isPayResult.value || isAfterSale.value)
const accountLabel = computed(() =>
  auth.user?.displayName ? `你好，${auth.user.displayName}` : '个人中心',
)
const afterSaleBackTo = computed(() => {
  const id = typeof route.params.id === 'string' ? route.params.id : ''
  return id ? `/orders/${id}` : '/orders'
})

/** 通过根元素类名配合移动端菜单样式；卸载时移除，避免影响后续页面。 */
watch(menuOpen, (open) => {
  document.documentElement.classList.toggle('nav-open', open)
})

watch(isCompactHeader, (compact) => {
  if (compact) closeMenu()
})

onUnmounted(() => {
  document.documentElement.classList.remove('nav-open')
})

function closeMenu() {
  menuOpen.value = false
}
</script>

<template>
  <header class="site-header" :class="{ 'site-header--open': menuOpen, 'site-header--compact': isCompactHeader }">
    <div class="wrap site-header__bar">
      <RouterLink class="logo" to="/" aria-label="智购商店首页" @click="closeMenu">
        <img class="logo__icon" :src="brandMark" alt="" aria-hidden="true" />
        <span class="logo__word">智购</span>
      </RouterLink>

      <nav v-if="isCheckout" class="header-nav" aria-label="结算导航">
        <RouterLink to="/cart">返回购物车</RouterLink>
        <RouterLink :to="accountTo">{{ accountLabel }}</RouterLink>
      </nav>

      <nav v-else-if="isPayResult" class="header-nav" aria-label="支付结果导航">
        <RouterLink to="/orders">我的订单</RouterLink>
      </nav>

      <nav v-else-if="isAfterSale" class="header-nav" aria-label="售后导航">
        <RouterLink :to="afterSaleBackTo">返回订单详情</RouterLink>
      </nav>

      <template v-else>

      <nav class="global-nav" aria-label="全局导航">
        <RouterLink
          v-for="item in links"
          :key="item.label"
          :to="item.to"
          custom
          v-slot="{ href, navigate }"
        >
          <a
            :href="href"
            :class="{ active: item.match() }"
            :aria-current="item.match() ? 'page' : undefined"
            @click="(event: MouseEvent) => { navigate(event); closeMenu() }"
          >
            {{ item.label }}
          </a>
        </RouterLink>
      </nav>

      <nav class="global-actions" aria-label="快捷操作">
        <RouterLink class="nav-icon" to="/search" aria-label="搜索" title="搜索" @click="closeMenu">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="m16 16 4 4" /></svg>
        </RouterLink>
        <RouterLink class="nav-icon nav-icon--bag" to="/cart" :aria-label="cartLabel" title="购物车" @click="closeMenu">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 8.5h11l1 12h-13l1-12Z" /><path d="M9 9V6.5a3 3 0 0 1 6 0V9" /></svg>
          <span
            v-if="cartBadge.count"
            class="nav-badge"
            :class="{ 'nav-badge--bump': cartBadge.bumped }"
          >
            {{ cartBadge.count > 99 ? '99+' : cartBadge.count }}
          </span>
        </RouterLink>
        <RouterLink class="nav-icon" :to="accountTo" aria-label="个人中心" title="个人中心" @click="closeMenu">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3.25" /><path d="M5.75 20a6.25 6.25 0 0 1 12.5 0" /></svg>
        </RouterLink>
        <button
          class="global-menu"
          type="button"
          :aria-label="menuOpen ? '关闭导航菜单' : '打开导航菜单'"
          :aria-expanded="menuOpen"
          @click="menuOpen = !menuOpen"
        >
          <svg v-if="menuOpen" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
          <svg v-else viewBox="0 0 24 24" aria-hidden="true"><path d="M5 8h14M5 16h14" /></svg>
        </button>
      </nav>
      </template>
    </div>
  </header>
</template>
