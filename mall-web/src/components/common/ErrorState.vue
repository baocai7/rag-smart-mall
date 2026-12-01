<script setup lang="ts">
/** 展示错误说明和可选 traceId，并向父页发出 retry；此处没有重试次数或退避策略。 */
import AppButton from './AppButton.vue'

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
    <h3>{{ title || '加载失败' }}</h3>
    <p>{{ description || '请稍后重试。依赖服务不可用时不会静默降级为假数据。' }}</p>
    <p v-if="traceId" class="error-state__trace">traceId: {{ traceId }}</p>
    <AppButton variant="ghost" @click="emit('retry')">
      {{ retryText || '重试' }}
    </AppButton>
    <slot />
  </div>
</template>

<style scoped>
.error-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  min-height: 220px;
  padding: 40px 24px;
  text-align: center;
}

.error-state h3,
.error-state p {
  margin: 0;
  max-width: 420px;
}

.error-state h3 {
  font-size: 22px;
  font-weight: 600;
}

.error-state p {
  color: var(--muted);
  font-size: 14px;
}

.error-state__trace {
  color: var(--ink-tertiary);
  font-family: var(--font-mono);
  font-size: 12px;
}

.error-state__illustration {
  display: block;
  width: min(100%, 260px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
}
</style>
