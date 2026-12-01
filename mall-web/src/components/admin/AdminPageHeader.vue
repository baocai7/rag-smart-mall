<script setup lang="ts">
/**
 * 后台管理页面通用页头组件
 * 用于展示页面编号标识、主标题、可选副标题描述及右侧操作插槽
 */

/** 组件入参定义 */
defineProps<{
  /** 页面唯一编号/英文标识（如 ADMIN-01） */
  pageId: string
  /** 页面主标题 */
  title: string
  /** 页面补充说明文案（可选） */
  description?: string
}>()
</script>

<template>
  <header class="admin-page-header">
    <div>
      <p class="typo-micro eyebrow">{{ pageId }}</p>
      <h1 class="typo-h1">{{ title }}</h1>
      <p v-if="description" class="typo-caption">{{ description }}</p>
    </div>
    <div class="admin-page-header__actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<style scoped>
.admin-page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 18px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border);
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-family: var(--font-mono);
}

h1 {
  margin: 0 0 6px;
}

.typo-caption {
  margin: 0;
  max-width: 48em;
}

.admin-page-header__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

@media (max-width: 720px) {
  .admin-page-header {
    flex-direction: column;
  }
}
</style>
