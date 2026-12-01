<script setup lang="ts">
/** 可复用空态视图，提供插图、说明和操作事件；空数据的原因和后续动作由父页决定。 */
import AppButton from './AppButton.vue'

defineProps<{
  title?: string
  description?: string
  actionText?: string
  illustration?: string
  illustrationAlt?: string
}>()

const emit = defineEmits<{
  action: []
}>()
</script>

<template>
  <div class="empty-state">
    <img
      v-if="illustration"
      class="empty-state__illustration"
      :src="illustration"
      :alt="illustrationAlt || ''"
      :aria-hidden="illustrationAlt ? undefined : true"
      loading="lazy"
    />
    <span v-else class="empty-state__glyph" aria-hidden="true" />
    <h3>{{ title || '暂无内容' }}</h3>
    <p>{{ description || '换个条件试试，或返回继续浏览。' }}</p>
    <AppButton v-if="actionText" variant="ghost" @click="emit('action')">
      {{ actionText }}
    </AppButton>
    <slot />
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  min-height: 220px;
  padding: 56px 24px;
  text-align: center;
}

.empty-state__glyph {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--primary-soft);
}

.empty-state__illustration {
  display: block;
  width: min(100%, 280px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
}

.empty-state h3,
.empty-state p {
  margin: 0;
  max-width: 360px;
}

.empty-state h3 {
  font-size: 22px;
  font-weight: 600;
}

.empty-state p {
  color: var(--muted);
  font-size: 14px;
}
</style>
