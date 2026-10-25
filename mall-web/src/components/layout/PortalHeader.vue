<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { sceneForCategoryId } from '@/constants/catalog-media'
import { useAuthStore } from '@/stores/auth'
import { useCartBadgeStore } from '@/stores/cartBadge'

const brandMark = '/branding/zhigou-selection-loop-v1.svg'

const route = useRoute()
const auth = useAuthStore()
const cartBadge = useCartBadgeStore()
const menuOpen = ref(false)

function categorySceneActive(scene: string) {
  if (route.path !== '/category') return false
  if (route.query.scene === scene) return true
  const categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : ''
  return sceneForCategoryId(categoryId) === scene
}

const links = [
  { to: '/', label: '商店', match: () => route.path === '/' },
  { to: '/category?scene=audio', label: '影音', match: () => categorySceneActive('audio') },
  { to: '/category?scene=office', label: '办公', match: () => categorySceneActive('office') },
  { to: '/category?scene=home', label: '智能家居', match: () => categorySceneActive('home') },
  { to: '/category?scene=wear', label: '穿戴', match: () => categorySceneActive('wear') },
  { to: '/assistant', label: 'AI 导购', match: () => route.path.startsWith('/assistant') },
  { to: '/orders', label: '订单', match: () => route.path.startsWith('/orders') },
] as const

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
