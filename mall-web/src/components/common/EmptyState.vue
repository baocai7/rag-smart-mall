<script setup lang="ts">
import { Box } from '@element-plus/icons-vue'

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
    <span v-if="!illustration" class="empty-state__glyph" aria-hidden="true">
      <el-icon><Box /></el-icon>
    </span>
    <h3 class="typo-h2">{{ title || '暂无内容' }}</h3>
    <p class="typo-caption">{{ description || '换个条件试试，或返回继续浏览。' }}</p>
    <el-button v-if="actionText" class="btn-brand" @click="emit('action')">
      {{ actionText }}
    </el-button>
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
  padding: 56px 24px;
  text-align: center;
  border: 1px solid var(--border-light);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
}

.empty-state__glyph {
  display: grid;
  width: 56px;
  height: 56px;
  place-items: center;
  font-size: 26px;
  color: var(--brand);
  background: var(--brand-soft);
  border-radius: 10px;
}

.empty-state__illustration {
  display: block;
  width: min(100%, 280px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
  border-radius: 16px;
}


.empty-state h3,
.empty-state p {
  margin: 0;
}

.empty-state p.typo-caption {
  max-width: 320px;
}
</style>
