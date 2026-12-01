<script setup lang="ts">
/**
 * 框架概览页：读取当前用户与界面设置，展示静态说明卡片。
 * 这里没有加载运营指标；业务工作台的数据请求在 Home.vue 中。
 */
import '@/styles/functional-pages.scss'
import { useUserStore } from '@/stores/user'
import { useSettingsStore } from '@/stores/settings'

const userStore = useUserStore()
const settingsStore = useSettingsStore()
</script>

<template>
  <div data-functional-page="Dashboard" class="dashboard-page">
    <div class="welcome-card">
      <h2>欢迎使用 {{ settingsStore.systemName }}</h2>
      <p>{{ userStore.realName }}，祝你工作愉快！</p>
    </div>
    <div class="stats-row">
      <div class="stat-card">
        <div class="stat-value">3</div>
        <div class="stat-label">布局模式</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">16</div>
        <div class="stat-label">主题色</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">2</div>
        <div class="stat-label">显示模式</div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dashboard-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.welcome-card {
  border-radius: var(--app-radius, 8px);
  padding: 28px 32px;
  background: var(--surface);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

html.dark .welcome-card {
  background: var(--primary);
}

.welcome-card h2 {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
  color: var(--ink);
}

html.dark .welcome-card h2 {
  color: var(--ink-2);
}

.welcome-card p {
  margin: 0;
  color: var(--ink-2);
  font-size: 14px;
}

.stats-row {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 16px;
}

.stat-card {
  background: var(--surface);
  border-radius: var(--app-radius, 8px);
  padding: 20px;
  text-align: center;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

html.dark .stat-card {
  background: var(--primary);
}

.stat-value {
  font-size: 32px;
  font-weight: 700;
  color: var(--el-color-primary);
}

.stat-label {
  font-size: 13px;
  color: var(--ink-2);
  margin-top: 4px;
}
</style>
