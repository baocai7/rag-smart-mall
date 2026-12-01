<script setup lang="ts">
/** 未找到页面的展示组件，文案可由调用方覆盖；路由匹配由路由配置负责。 */
import { RouterLink } from 'vue-router'

defineProps<{
  title?: string
  description?: string
}>()
</script>

<template>
  <div class="not-found-page">
    <div class="wrap">
      <div class="empty not-found">
        <div class="empty__icon" aria-hidden="true">
          <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <circle cx="11" cy="11" r="8" />
            <path d="m21 21-4.3-4.3" />
          </svg>
        </div>
        <p class="micro">404</p>
        <h1>{{ title || '页面不存在' }}</h1>
        <p>{{ description || '这个地址没有对应页面。可以从商店继续逛，或让 AI 导购帮你找商品。' }}</p>
        <div class="catalog-empty__actions">
          <RouterLink class="btn btn--cta" to="/">返回首页</RouterLink>
          <RouterLink class="btn btn--ghost" to="/assistant">问 AI 导购</RouterLink>
        </div>
      </div>
    </div>
  </div>
</template>
