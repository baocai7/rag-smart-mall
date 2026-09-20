<script setup lang="ts">
import { useUserStore } from '@/stores/user'
import { useSettingsStore } from '@/stores/settings'

const userStore = useUserStore()
const settingsStore = useSettingsStore()
</script>

<template>
  <div class="home-page">
    <div class="welcome-card">
      <div class="welcome-text">
        <h2>欢迎回来，{{ userStore.realName }}</h2>
        <p>当前系统：{{ settingsStore.systemName }}</p>
      </div>
    </div>
    <div class="info-cards">
      <div class="info-card">
        <div class="info-icon" style="background: rgba(99, 102, 241, 0.1); color: #6366f1;">
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 12l2-2m0 0l7-7 7 7M5 10v10a1 1 0 001 1h3m10-11l2 2m-2-2v10a1 1 0 01-1 1h-3m-4 0a1 1 0 01-1-1v-4a1 1 0 011-1h2a1 1 0 011 1v4a1 1 0 01-1 1"/></svg>
        </div>
        <div class="info-data">
          <div class="info-value">0</div>
          <div class="info-label">项目数</div>
        </div>
      </div>
      <div class="info-card">
        <div class="info-icon" style="background: rgba(16, 185, 129, 0.1); color: #10b981;">
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z"/></svg>
        </div>
        <div class="info-data">
          <div class="info-value">0</div>
          <div class="info-label">模板数</div>
        </div>
      </div>
      <div class="info-card">
        <div class="info-icon" style="background: rgba(245, 158, 11, 0.1); color: #f59e0b;">
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z"/></svg>
        </div>
        <div class="info-data">
          <div class="info-value">0</div>
          <div class="info-label">生成次数</div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.home-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.welcome-card {
  background: linear-gradient(135deg, var(--el-color-primary), var(--el-color-primary));
  border-radius: var(--app-radius, 8px);
  padding: 28px 32px;
  color: #fff;
}

.welcome-text h2 {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
}

.welcome-text p {
  margin: 0;
  font-size: 14px;
  opacity: 0.85;
}

.info-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 16px;
}

.info-card {
  background: #fff;
  border-radius: var(--app-radius, 8px);
  padding: 20px;
  display: flex;
  align-items: center;
  gap: 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

html.dark .info-card {
  background: #1f1f1f;
}

.info-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.info-data {
  display: flex;
  flex-direction: column;
}

.info-value {
  font-size: 24px;
  font-weight: 700;
  color: #1f2937;
}

html.dark .info-value {
  color: #e5e5e5;
}

.info-label {
  font-size: 12px;
  color: #9ca3af;
  margin-top: 2px;
}
</style>
