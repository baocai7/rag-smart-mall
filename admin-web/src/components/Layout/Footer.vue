<script setup lang="ts">
import { useSettingsStore } from '@/stores/settings'

const settingsStore = useSettingsStore()
</script>

<template>
  <div class="app-footer" v-if="settingsStore.showFooter">
    <span>{{ settingsStore.copyright }}</span>
  </div>
</template>

<style scoped>
.app-footer {
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #9ca3af;
  border-top: 1px solid #e5e7eb;
  background: #fff;
  transition: all 0.3s;
}

html.dark .app-footer {
  background: #1f1f1f;
  border-color: #333;
  color: #6b7280;
}
</style>
