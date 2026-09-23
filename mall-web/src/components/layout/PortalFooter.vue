<script setup lang="ts">
import { RouterLink } from 'vue-router'

withDefaults(
  defineProps<{
    variant?: 'full' | 'minimal'
  }>(),
  { variant: 'full' },
)

const brandMark = '/branding/zhigou-selection-loop-v1.svg'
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
        <RouterLink to="/orders?status=AFTER_SALE">退款与售后</RouterLink>
      </div>
      <div>
        <h4>账户</h4>
        <RouterLink to="/account">个人中心</RouterLink>
        <RouterLink to="/account/addresses">收货地址</RouterLink>
        <RouterLink to="/account/privacy">隐私设置</RouterLink>
      </div>
    </div>
    <div class="site-footer__bottom">© 2026 智购商城 · 本科毕业设计演示项目 · 数据为本地 Mock</div>
  </footer>
</template>
