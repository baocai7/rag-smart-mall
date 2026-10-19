<script setup lang="ts">
/**
 * B18 RAG 质量报表 —— Day60 后 P1 设计骨架。
 * 对照原型 quality.html。检索质量（Recall/MRR）、用户问题分布与降级事件追踪。
 */
import { ref } from 'vue'

const timeRange = ref('today')
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B18</p>
        <h1>RAG 质量报表</h1>
        <p class="caption">
          设计骨架对照原型 quality.html。统计多轮问答服务水平、引用命中率、离线评测指标与服务降级事件。
        </p>
      </div>
      <div class="head-actions">
        <el-radio-group v-model="timeRange" size="small" disabled>
          <el-radio-button label="today">今日</el-radio-button>
          <el-radio-button label="7d">近 7 天</el-radio-button>
          <el-radio-button label="30d">近 30 天</el-radio-button>
        </el-radio-group>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/ai/quality 聚合报表 API。本页指标与进度条为原型设计约定骨架，待质量评测与可观测性模块开放后接通真实统计数据。"
    />

    <div class="stat-grid mb-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">回答总数</span>
        <p class="num">—</p>
        <span class="trend">指标待接通</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">引用命中率</span>
        <p class="num">—</p>
        <span class="trend">目标 ≥ 95%</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">拒答率（边界外）</span>
        <p class="num">—</p>
        <span class="trend">合规安全边界</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">P95 首字延迟</span>
        <p class="num">—</p>
        <span class="trend">目标 ≤ 2s</span>
      </el-card>
    </div>

    <div class="grid-2">
      <!-- 检索质量评测骨架 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>检索质量（黄金集离线评测 · 设计约定）</strong>
          </div>
        </template>
        <div class="metric-item">
          <div class="metric-label"><span>Recall@10</span><strong>0.912</strong></div>
          <el-progress :percentage="91.2" :stroke-width="8" :show-text="false" />
        </div>
        <div class="metric-item">
          <div class="metric-label"><span>MRR</span><strong>0.847</strong></div>
          <el-progress :percentage="84.7" :stroke-width="8" :show-text="false" status="warning" />
        </div>
        <div class="metric-item">
          <div class="metric-label"><span>引用正确率</span><strong>0.963</strong></div>
          <el-progress :percentage="96.3" :stroke-width="8" :show-text="false" status="success" />
        </div>
        <p class="caption mt-12">
          评测约定：EVAL-20260901-03 · 黄金集 v5（120 题）· 定时自动触发
        </p>
      </el-card>

      <!-- 用户意图分布 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>用户问题意图分布（设计约定）</strong>
          </div>
        </template>
        <el-table :data="[]" empty-text="当前无意图聚类与统计 API 数据" stripe>
          <el-table-column label="意图" />
          <el-table-column label="占比" width="80" />
          <el-table-column label="引用率" width="100" />
          <el-table-column label="点踩率" width="80" />
        </el-table>
        <p class="caption mt-12">分类覆盖商品选购建议、售后政策咨询、订单物流查询及边界外拒答。</p>
      </el-card>
    </div>

    <el-card shadow="never" class="mt-16">
      <template #header>
        <div class="card-head">
          <strong>降级与告警事件记录（设计约定）</strong>
        </div>
      </template>
      <el-table :data="[]" empty-text="近 7 天无降级告警事件" stripe>
        <el-table-column label="时间" width="160" />
        <el-table-column label="事件" min-width="200" />
        <el-table-column label="影响" min-width="260" />
        <el-table-column label="持续时间" width="120" />
        <el-table-column label="状态" width="100" />
      </el-table>
    </el-card>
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
.mt-12 {
  margin-top: 12px;
}
.mt-16 {
  margin-top: 16px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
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
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.metric-item {
  margin-bottom: 12px;
}
.metric-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 4px;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
