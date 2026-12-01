<script setup lang="ts">
/**
 * 后台布局底部版权栏组件。
 * 受设置 Store 中的 `showFooter` 控制显隐，并展示配置的版权文案。
 */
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
