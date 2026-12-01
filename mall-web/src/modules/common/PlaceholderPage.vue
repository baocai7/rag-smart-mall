<script setup lang="ts">
/** 未展开业务页面的展示占位，显示传入编号、标题和说明，不实现对应业务操作。 */
defineProps<{
  title: string
  pageId: string
  description?: string
}>()
</script>

<template>
  <div class="page-container placeholder">
    <p class="typo-caption eyebrow">后续迭代页面 · {{ pageId }}</p>
    <h1 class="typo-h1">{{ title }}</h1>
    <p class="typo-caption">
      {{ description || '该功能正在完善，请先使用已开放的商城功能。' }}
    </p>
    <div class="placeholder__box">
      <slot>
        <p class="typo-caption">UI 结构将按设计说明书继续实现。</p>
      </slot>
    </div>
  </div>
</template>

<style scoped>
.placeholder {
  padding: 40px 0;
}

.eyebrow {
  margin: 0 0 8px;
  color: var(--ai);
  font-weight: 600;
}

.placeholder h1 {
  margin: 0 0 8px;
}

.placeholder > .typo-caption {
  margin: 0 0 20px;
}

.placeholder__box {
  padding: 24px;
  background: var(--bg-surface);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-lg);
}
</style>
