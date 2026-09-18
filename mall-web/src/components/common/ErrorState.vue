<script setup lang="ts">
defineProps<{
  title?: string
  description?: string
  traceId?: string
  retryText?: string
  illustration?: string
  illustrationAlt?: string
}>()

const emit = defineEmits<{
  retry: []
}>()
</script>

<template>
  <div class="error-state">
    <img
      v-if="illustration"
      class="error-state__illustration"
      :src="illustration"
      :alt="illustrationAlt || ''"
      :aria-hidden="illustrationAlt ? undefined : true"
      loading="lazy"
    />
    <h3 class="typo-h3">{{ title || '加载失败' }}</h3>
    <p class="typo-caption">{{ description || '请稍后重试。依赖服务不可用时不会静默降级为假数据。' }}</p>
    <p v-if="traceId" class="typo-micro error-state__trace">traceId: {{ traceId }}</p>
    <el-button type="primary" plain @click="emit('retry')">
      {{ retryText || '重试' }}
    </el-button>
  </div>
</template>

<style scoped>
.error-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-3);
  padding: 40px 24px;
  text-align: center;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-sm);
}

.error-state h3,
.error-state p {
  margin: 0;
}

.error-state__trace {
  color: var(--ink-tertiary);
  font-family: var(--font-mono);
}

.error-state__illustration {
  display: block;
  width: min(100%, 260px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
  border-radius: 16px;
}
</style>
