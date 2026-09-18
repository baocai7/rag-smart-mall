<script setup lang="ts">
defineProps<{
  text?: string
}>()
</script>

<template>
  <div class="page-loading" role="status" aria-live="polite">
    <el-skeleton :rows="4" animated />
    <p class="typo-caption">{{ text || '加载中…' }}</p>
  </div>
</template>

<style scoped>
.page-loading {
  padding: var(--space-5);
}

.page-loading p {
  margin: var(--space-4) 0 0;
  text-align: center;
}
</style>
