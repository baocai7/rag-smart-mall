<script setup lang="ts">
/** 展示调用方传入的降级文案与提示类型；本组件不判断服务健康，也不执行自动恢复。 */
defineProps<{
  message: string
  type?: 'warning' | 'info' | 'danger'
}>()
</script>

<template>
  <div class="degraded-banner" :class="`degraded-banner--${type || 'warning'}`" role="alert">
    <span class="typo-micro mark">提示</span>
    <span>{{ message }}</span>
  </div>
</template>

<style scoped>
.degraded-banner {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 40px;
  padding: 8px 16px;
  font-size: var(--fs-caption);
  line-height: var(--lh-caption);
  font-weight: 600;
  border-bottom: 1px solid var(--border);
}

.mark {
  flex: 0 0 auto;
  padding: 3px 7px;
  border: 0;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.62);
}

.degraded-banner--warning {
  background: var(--warning-soft);
  color: var(--warning);
}

.degraded-banner--info {
  background: var(--cta-soft);
  color: var(--cta);
}

.degraded-banner--danger {
  background: var(--danger-soft);
  color: var(--danger);
}
</style>
