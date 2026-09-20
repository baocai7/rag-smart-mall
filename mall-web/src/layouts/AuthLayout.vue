<script setup lang="ts">
import { RouterLink } from 'vue-router'

const brandMark = '/branding/zhigou-selection-loop-v1.svg'
</script>

<template>
  <div class="auth-page">
    <a class="skip-link" href="#auth-main">跳到登录区域</a>
    <main id="auth-main">
      <div class="auth-card">
        <RouterLink class="logo" to="/" aria-label="返回首页">
          <img class="logo__icon" :src="brandMark" alt="" aria-hidden="true" />
          <span class="logo__word">智购</span>
        </RouterLink>
        <p class="caption">登录后可同步购物车、查看订单、使用完整 AI 功能</p>
        <RouterView />
      </div>
    </main>
  </div>
</template>
