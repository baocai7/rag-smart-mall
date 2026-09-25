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
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 40px;
  margin-top: 16px;
  font-size: var(--fs-micro);
  color: var(--muted);
}
</style>
