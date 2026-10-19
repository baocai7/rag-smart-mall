<script setup lang="ts">
/**
 * B21 系统参数 —— Day60 设计骨架。
 * 对照原型 settings.html。无 Admin Config API：不持久化参数修改，按钮禁用。
 */
import { ref } from 'vue'

const featureToggles = ref({
  aiChat: true,
  aiGuide: true,
  recommendation: true,
  guestAiChat: true,
})

const limits = ref({
  guestRateLimit: '20',
  userRateLimit: '100',
  maxCitations: '5',
  modelTimeoutSeconds: '15',
  orderRetentionMinutes: '30',
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B21</p>
        <h1>系统参数</h1>
        <p class="caption">
          设计骨架对照原型 settings.html。集中管理功能开关、调用限额与降级阈值。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="primary">配置版本 v23 · 已发布</el-tag>
        <el-tooltip content="系统参数发布 API 未开放" placement="top">
          <span><el-button type="primary" disabled>发布变更</el-button></span>
        </el-tooltip>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 GET/POST /admin/platform/config 或版本发布 API。下列功能开关、限额与降级配置为设计约定与原型展示，暂未接通后端持久化。"
    />

    <div class="grid-2">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>功能开关</strong>
          </div>
        </template>
        <div class="toggle-list">
          <div class="toggle-item">
            <div>
              <strong>AI 问答</strong>
              <p class="caption">关闭后前台入口隐藏</p>
            </div>
            <el-switch v-model="featureToggles.aiChat" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>AI 导购模式</strong>
              <p class="caption">对话式引导推荐</p>
            </div>
            <el-switch v-model="featureToggles.aiGuide" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>首页推荐位</strong>
              <p class="caption">按热门 / 新品 / 场景规则展示；不采集行为做个性化推荐</p>
            </div>
            <el-switch v-model="featureToggles.recommendation" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>游客 AI 问答</strong>
              <p class="caption">未登录也可使用（限流更严格）</p>
            </div>
            <el-switch v-model="featureToggles.guestAiChat" disabled />
          </div>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>限额与降级</strong>
          </div>
        </template>
        <div class="field-list">
          <div class="field-item">
            <label>游客问答限流（次/小时/IP）</label>
            <el-input v-model="limits.guestRateLimit" disabled />
          </div>
          <div class="field-item">
            <label>登录用户问答限流（次/小时）</label>
            <el-input v-model="limits.userRateLimit" disabled />
          </div>
          <div class="field-item">
            <label>单次回答最大引用数</label>
            <el-input v-model="limits.maxCitations" disabled />
          </div>
          <div class="field-item">
            <label>模型超时阈值（秒）</label>
            <el-input v-model="limits.modelTimeoutSeconds" disabled />
            <p class="hint">超时后自动降级为关键词检索回答并标注「降级模式」</p>
          </div>
          <div class="field-item">
            <label>订单支付保留时长（分钟）</label>
            <el-input v-model="limits.orderRetentionMinutes" disabled />
          </div>
        </div>
      </el-card>
    </div>

    <el-card shadow="never" class="mt-16">
      <template #header>
        <div class="card-head">
          <strong>配置变更历史（设计约定）</strong>
        </div>
      </template>
      <el-timeline>
        <el-timeline-item timestamp="09-01 10:00 · 管理员" type="primary">
          <p class="timeline-text">发布 v23：游客限流 10 → 20 次/小时</p>
        </el-timeline-item>
        <el-timeline-item timestamp="08-28 15:20 · 管理员">
          <p class="timeline-text">发布 v22：开启 AI 导购模式</p>
        </el-timeline-item>
        <el-timeline-item timestamp="08-20 09:05 · 管理员">
          <p class="timeline-text">发布 v21：模型超时阈值 10s → 15s</p>
        </el-timeline-item>
      </el-timeline>
    </el-card>
  </div>
</template>

<style scoped>
.gov-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.head-actions {
  display: flex;
  gap: 12px;
  align-items: center;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: #909399;
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.toggle-list {
  display: flex;
  flex-direction: column;
}
.toggle-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.toggle-item:last-child {
  border-bottom: none;
}
.field-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.field-item label {
  display: block;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}
.hint {
  margin: 4px 0 0;
  font-size: 12px;
  color: #909399;
}
.timeline-text {
  margin: 0;
  font-size: 13px;
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
