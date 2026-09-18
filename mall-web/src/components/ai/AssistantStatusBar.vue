<script setup lang="ts">
import { Connection } from '@element-plus/icons-vue'
import type { AssistantStatus } from '@/types/assistant'

defineProps<{
  status: AssistantStatus
  label: string
  toolName?: string
  traceId?: string
}>()
</script>

<template>
  <div
    class="status-bar"
    :class="{
      'is-active': ['CONNECTING', 'RETRIEVING', 'TOOL_CALLING', 'GENERATING'].includes(status),
      'is-ai': status === 'RETRIEVING' || status === 'TOOL_CALLING' || status === 'GENERATING',
      'is-bad': status === 'FAILED' || status === 'CANCELLED',
      'is-warn': status === 'DEGRADED',
    }"
    role="status"
  >
    <el-icon aria-hidden="true"><Connection /></el-icon>
    <span class="typo-micro">{{ label }}</span>
    <span v-if="toolName && status === 'TOOL_CALLING'" class="typo-caption tool">{{ toolName }}</span>
    <span class="track" aria-hidden="true" />
    <span v-if="traceId" class="typo-micro trace">traceId {{ traceId }}</span>
  </div>
</template>

<style scoped>
.status-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  width: min(calc(100% - 64px), 780px);
  min-height: 30px;
  padding: 4px 0;
  margin: 8px auto 0;
  color: var(--ink-secondary);
  background: transparent;
  border-bottom: 1px solid #ededee;
}

.status-bar.is-ai {
  color: var(--ai);
}

.status-bar.is-warn {
  color: var(--warning);
}

.status-bar.is-bad {
  color: var(--danger);
}

.track {
  width: 40px;
  height: 2px;
  margin-left: 4px;
  background: currentColor;
  opacity: 0.35;
  transform-origin: left;
}

.is-active .track {
  opacity: 1;
  animation: pulse-track 1s ease-in-out infinite;
}

.tool {
  color: inherit;
}

.trace {
  margin-left: auto;
  font-family: var(--font-mono);
  opacity: 0.85;
}

@media (prefers-reduced-motion: reduce) {
  .is-active .track {
    animation: none;
  }
}

@media (max-width: 640px) {
  .status-bar {
    width: calc(100% - 32px);
  }

  .trace {
    display: none;
  }
}
</style>
