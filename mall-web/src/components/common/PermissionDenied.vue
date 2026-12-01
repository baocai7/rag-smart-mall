<script setup lang="ts">
/** 权限不足提示视图，不实施鉴权；路由和接口仍需各自判断访问权限。 */
defineProps<{
  title?: string
  message?: string
}>()
</script>

<template>
  <div class="permission-denied" role="alert">
    <h3 class="typo-h3">{{ title || '没有权限' }}</h3>
    <p class="typo-caption">{{ message || '当前账号不能访问该内容。权限以服务端裁决为准。' }}</p>
  </div>
</template>

<style scoped>
.permission-denied {
  padding: 40px 24px;
  text-align: center;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.permission-denied h3,
.permission-denied p {
  margin: 0 0 8px;
}
</style>
