<!--
  商城前台主布局壳组件
  负责组装顶部导航栏、首页专属促销条、主页面内容区、页脚以及全局悬浮 AI 导购抽屉
-->
<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import PortalHeader from '@/components/layout/PortalHeader.vue'
import PortalFooter from '@/components/layout/PortalFooter.vue'
import AssistantDrawer from '@/components/ai/AssistantDrawer.vue'

const route = useRoute()

/** 当前是否处于商城首页 */
const isHome = computed(() => route.path === '/')

/**
 * 判断当前路由是否属于纯白底的电商核心交易/导购页面
 * 匹配首页、分类、搜索、购物车、结算、AI 助手、商品详情、支付结果及订单详情页
 */
const isCommerceSurface = computed(() => {
  const path = route.path
  return (
    path === '/' ||
    path === '/category' ||
    path === '/search' ||
    path === '/cart' ||
    path === '/checkout' ||
    path === '/assistant' ||
    path.startsWith('/product/') ||
    path.startsWith('/pay-result/') ||
    /^\/orders\/[^/]+/.test(path)
  )
})

/** 当前是否处于全屏 AI 导购助手页（隐藏页脚并限制主区域溢出滚动） */
const isAssistant = computed(() => route.path === '/assistant')

/** 当前是否处于结算页（隐藏常规页脚以聚焦下单流程） */
const isCheckout = computed(() => route.path === '/checkout')

/** 当前是否处于支付结果页 */
const isPayResult = computed(() => route.path.startsWith('/pay-result/'))

/** 当前是否处于 404 未找到页面 */
const isNotFound = computed(() => route.name === 'not-found')
</script>

<template>
  <div class="portal-shell" :class="{ 'home-page': isHome, 'commerce-page': isCommerceSurface || isNotFound, 'assistant-shell': isAssistant, 'checkout-page': isCheckout, 'pay-result-page': isPayResult }">
    <a class="skip-link" href="#main-content">跳到主要内容</a>
    <PortalHeader />
    <div v-if="isHome" class="store-promo">
      学生认证后购买指定商品可享专属优惠。<RouterLink to="/category">进一步了解 <span aria-hidden="true">›</span></RouterLink>
    </div>
    <main id="main-content">
      <RouterView />
    </main>
    <PortalFooter v-if="!isAssistant && !isCheckout" />
    <AssistantDrawer />
  </div>
</template>

<style scoped>
.portal-shell {
  min-height: 100svh;
  display: flex;
  flex-direction: column;
  background: #fff;
}

.portal-shell:not(.home-page):not(.commerce-page) {
  background: #f5f5f7;
}

main {
  flex: 1;
}

.assistant-shell main {
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.assistant-shell {
  overflow: hidden;
}
</style>
