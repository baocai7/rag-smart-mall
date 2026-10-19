<script setup lang="ts">
/**
 * B14 咨询队列 —— Day59 设计骨架。
 * 对照原型 inbox.html。客服只见脱敏摘要与会话接管入口，无假造的会话数据。
 */
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B14</p>
        <h1>咨询队列</h1>
        <p class="caption">
          设计骨架对照原型 inbox.html。AI 置信度低、用户点踩或主动请求人工时进入本队列，摘要严格脱敏。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="success">客服在线 · 活动工单 0/1</el-tag>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 GET /admin/cs/inbox 或会话工单流转 API。下列列表与排队统计为设计约定展示，真实工单将在后端客服模块开放后接入。"
    />

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="工单规则"
      description="每个客服同一时间只允许一个活动工单；AI 低置信度、用户点踩或主动请求人工时进入本队列，摘要已脱敏。"
    />

    <el-card shadow="never">
      <el-table :data="[]" empty-text="当前队列暂无待接管咨询" stripe>
        <el-table-column label="优先级" width="100" />
        <el-table-column label="会话" width="120" />
        <el-table-column label="来源" width="160" />
        <el-table-column label="脱敏摘要" min-width="260" />
        <el-table-column label="等待时间" width="120" />
        <el-table-column label="触发原因" width="160" />
        <el-table-column label="操作" width="100">
          <template #default>
            <el-tooltip content="接管 API 未开放" placement="top">
              <span><el-button link type="primary" disabled>接管</el-button></span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <div class="stat-grid mt-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">今日接管</span>
        <p class="num">—</p>
        <span class="trend">平均响应 —</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">AI 独立解决率</span>
        <p class="num">—</p>
        <span class="trend">指标待接通</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">当前排队</span>
        <p class="num">0</p>
        <span class="trend">等待客服介入</span>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.cs-page {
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
.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.stat-card {
  display: flex;
  flex-direction: column;
}
.num {
  font-size: 24px;
  font-weight: 700;
  margin: 8px 0;
  color: var(--el-text-color-primary);
}
.trend {
  font-size: 12px;
  color: #909399;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
