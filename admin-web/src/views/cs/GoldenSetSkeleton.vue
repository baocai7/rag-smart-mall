<script setup lang="ts">
/**
 * B19 黄金问题集 —— Day60 后 P1 设计骨架。
 * 对照原型 golden-set.html。数据集版本冻结、评测案例列表与评测运行结果分析。
 */
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B19</p>
        <h1>黄金问题集</h1>
        <p class="caption">
          设计骨架对照原型 golden-set.html。维护基准问答评测题库，版本冻结保障评测可复现性，自动化检验 RAG 检索与回答质量。
        </p>
      </div>
      <div class="head-actions">
        <el-tooltip content="新建数据集 API 未开放" placement="top">
          <span><el-button size="small" disabled>＋ 新建数据集</el-button></span>
        </el-tooltip>
        <el-tooltip content="评测执行 API 未开放" placement="top">
          <span><el-button type="primary" size="small" disabled>▶ 运行评测</el-button></span>
        </el-tooltip>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/ai/evaluations 评测集管理或异步评测调度 API。本页展示评测题库组织结构与指标回显约定。"
    />

    <div class="dataset-layout">
      <!-- 数据集侧栏 -->
      <div class="dataset-sidebar">
        <el-card shadow="never">
          <template #header>
            <strong>评测数据集</strong>
          </template>
          <div class="set-list">
            <div class="set-card set-card--active">
              <strong>商城问答黄金集 v5</strong>
              <p class="caption">120 题 · 版本冻结 · 当前使用</p>
            </div>
            <div class="set-card">
              <strong>商城问答黄金集 v4</strong>
              <p class="caption">98 题 · 已归档</p>
            </div>
            <div class="set-card">
              <strong>拒答边界专项集 v2</strong>
              <p class="caption">30 题 · 版本冻结</p>
            </div>
          </div>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            class="mt-12"
            title="版本冻结规则"
            description="评测中的数据集版本会被自动冻结，防止边改边测导致评测结果不可复现。"
          />
        </el-card>
      </div>

      <!-- 案例详情与运行结果 -->
      <div class="cases-area">
        <el-card shadow="never" class="mb-16">
          <template #header>
            <strong>基准测试案例（设计约定）</strong>
          </template>
          <el-table :data="[]" empty-text="当前无评测案例 API 数据" stripe>
            <el-table-column label="#" width="60" />
            <el-table-column label="问题" min-width="180" />
            <el-table-column label="期望行为" min-width="180" />
            <el-table-column label="期望来源" min-width="140" />
            <el-table-column label="最近结果" width="100" />
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <strong>最近评测运行结果（设计约定）</strong>
              <el-tag type="info">EVAL 记录待接通</el-tag>
            </div>
          </template>
          <div class="eval-stats">
            <div class="stat-box">
              <p class="num">—</p>
              <span class="caption">通过案例</span>
            </div>
            <div class="stat-box">
              <p class="num">—</p>
              <span class="caption">Recall@10</span>
            </div>
            <div class="stat-box">
              <p class="num">—</p>
              <span class="caption">失败案例分析</span>
            </div>
          </div>
        </el-card>
      </div>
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
.mt-12 {
  margin-top: 12px;
}
.dataset-layout {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
}
.set-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.set-card {
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  cursor: pointer;
}
.set-card--active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.eval-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  text-align: center;
}
.stat-box .num {
  font-size: 24px;
  font-weight: 700;
  margin: 0 0 6px;
  color: var(--el-text-color-primary);
}
@media (max-width: 900px) {
  .dataset-layout {
    grid-template-columns: 1fr;
  }
}
</style>
