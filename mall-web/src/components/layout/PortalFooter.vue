<script setup lang="ts">
/** 商城页脚按运行配置展示数据来源说明；开关仅描述接入模式，不代表当前后端请求已经成功。 */
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { runtimeConfig } from '@/app/runtime-config'

withDefaults(
  defineProps<{
    variant?: 'full' | 'minimal'
  }>(),
  { variant: 'full' },
)

const brandMark = '/branding/zhigou-selection-loop-v1.svg'
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)
const anyRealBypass = computed(
  () =>
    runtimeConfig.VITE_USE_REAL_ACCOUNT_API ||
    runtimeConfig.VITE_USE_REAL_CATEGORY_API ||
    runtimeConfig.VITE_USE_REAL_PRODUCT_API ||
    runtimeConfig.VITE_USE_REAL_CART_API ||
    runtimeConfig.VITE_USE_REAL_CHECKOUT_API ||
    runtimeConfig.VITE_USE_REAL_ORDER_API,
)
const footerDataNote = computed(() =>
  anyRealBypass.value
    ? '部分域已接真实 /api/v1；关键词搜索与 AI 知识库仍为演示'
    : '数据为本地 Mock',
)
</script>

<template>
  <footer class="site-footer" :class="{ 'site-footer--minimal': variant === 'minimal' }">
    <div v-if="variant === 'full'" class="wrap">
      <div>
        <RouterLink class="logo" to="/" aria-label="智购商店首页">
          <img class="logo__icon" :src="brandMark" alt="" aria-hidden="true" />
          <span class="logo__word">智购</span>
        </RouterLink>
        <p>有依据的 AI 智能购物商城</p>
      </div>
      <div>
        <h4>选购</h4>
        <RouterLink to="/category">全部商品</RouterLink>
        <RouterLink to="/search">搜索商品</RouterLink>
        <RouterLink to="/cart">购物车</RouterLink>
      </div>
      <div>
        <h4>服务</h4>
        <RouterLink to="/assistant">AI 助手</RouterLink>
        <RouterLink to="/orders">订单与物流</RouterLink>
        <RouterLink v-if="!realOrder" to="/orders?status=AFTER_SALE">退款与售后</RouterLink>
        <span v-else class="site-footer__muted" title="售后为 P1，真实订单旁路下未开放">退款与售后（P1）</span>
      </div>
      <div>
        <h4>账户</h4>
        <RouterLink to="/account">个人中心</RouterLink>
        <RouterLink to="/account/addresses">收货地址</RouterLink>
        <RouterLink to="/account/privacy">隐私设置</RouterLink>
      </div>
    </div>
    <div class="site-footer__bottom">© 2026 智购商城 · 本科毕业设计演示项目 · {{ footerDataNote }}</div>
  </footer>
</template>
