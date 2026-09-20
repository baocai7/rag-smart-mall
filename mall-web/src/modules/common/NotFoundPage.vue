<script setup lang="ts">
import { RouterLink } from 'vue-router'

defineProps<{
  title?: string
  description?: string
}>()
</script>

<template>
  <div class="page-container not-found">
    <p class="typo-caption">404</p>
    <h1 class="typo-h1">{{ title || '页面不存在' }}</h1>
    <p class="typo-caption">{{ description || '请通过顶栏返回首页，避免停留在死胡同。' }}</p>
    <RouterLink class="not-found__link" to="/">返回首页</RouterLink>
  </div>
</template>

<style scoped>
.not-found {
  padding: 64px 0;
  text-align: center;
}

.not-found p,
.not-found h1 {
  margin: 0 0 8px;
}

.not-found__link {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  margin-top: 16px;
  font-weight: 600;
}
</style>
