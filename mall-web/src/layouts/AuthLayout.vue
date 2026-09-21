<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

const brandMark = '/branding/zhigou-selection-loop-v1.svg'
const route = useRoute()
const isRegister = computed(() => route.name === 'register')
const caption = computed(() =>
  typeof route.meta.authCaption === 'string'
    ? route.meta.authCaption
    : '登录后可同步购物车、查看订单、使用完整 AI 功能',
)
</script>

<template>
  <div class="auth-page">
    <a class="skip-link" href="#auth-main">跳到登录区域</a>
    <main id="auth-main">
      <div class="auth-card" :class="{ 'auth-card--wide': isRegister }">
        <RouterLink class="logo" to="/" aria-label="返回首页">
          <img class="logo__icon" :src="brandMark" alt="" aria-hidden="true" />
          <span>智购<small>AI SHOPPING</small></span>
        </RouterLink>
        <p class="caption">{{ caption }}</p>
        <RouterView />
      </div>
    </main>
  </div>
</template>
