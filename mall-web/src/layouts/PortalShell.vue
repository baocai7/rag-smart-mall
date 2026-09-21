<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import PortalHeader from '@/components/layout/PortalHeader.vue'
import PortalFooter from '@/components/layout/PortalFooter.vue'
import AssistantDrawer from '@/components/ai/AssistantDrawer.vue'

const route = useRoute()
const isHome = computed(() => route.path === '/')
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
const isAssistant = computed(() => route.path === '/assistant')
const isCheckout = computed(() => route.path === '/checkout')
const isPayResult = computed(() => route.path.startsWith('/pay-result/'))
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
