<script setup lang="ts">
/**
 * B26 搜索分析 —— P2 / 可选设计骨架。
 * 对照原型 analytics.html。空态明确说明依赖 mall_search_log 线上积累规模，达到阈值后开放。
 */
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B26（可选）</p>
        <h1>搜索分析</h1>
        <p class="caption">
          设计骨架对照原型 analytics.html。统计查询词分布、零结果率与搜索点击加购漏斗。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="info">P2 可选 · 无数据时明确空态</el-tag>
      </div>
    </header>

    <el-card shadow="never" class="empty-card mb-16">
      <el-empty description="搜索分析数据尚未积累">
        <template #description>
          <div class="empty-text">
            <h3>搜索分析数据尚未积累</h3>
            <p>
              本模块统计查询词分布、零结果率与点击漏斗，依赖一定规模的线上搜索日志（<code>mall_search_log</code>）。当前演示环境数据量不足，达到阈值（≥500 次搜索）后自动开放。以下为模块上线后的界面结构预览。
            </p>
          </div>
        </template>
      </el-empty>
    </el-card>

    <!-- 界面结构预览（半透明只读） -->
    <div class="preview-area">
      <div class="stat-grid mb-16">
        <el-card shadow="never" class="stat-card">
          <span class="caption">今日搜索次数</span>
          <p class="num">—</p>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <span class="caption">零结果率</span>
          <p class="num">—</p>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <span class="caption">搜索 → 点击率</span>
          <p class="num">—</p>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <span class="caption">点击 → 加购率</span>
          <p class="num">—</p>
        </el-card>
      </div>

      <div class="grid-2">
        <el-card shadow="never">
          <template #header>
            <strong>热门查询词 Top 10</strong>
          </template>
          <el-table :data="[]" empty-text="数据阈值未达成（需 ≥500 次搜索）" stripe>
            <el-table-column label="查询词" />
            <el-table-column label="次数" width="100" />
            <el-table-column label="零结果" width="100" />
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <strong>零结果查询（需优化）</strong>
          </template>
          <el-table :data="[]" empty-text="数据阈值未达成（需 ≥500 次搜索）" stripe>
            <el-table-column label="查询词" />
            <el-table-column label="次数" width="100" />
            <el-table-column label="建议动作" width="120" />
          </el-table>
        </el-card>
      </div>
    </div>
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
.empty-card {
  text-align: center;
  padding: 20px 0;
}
.empty-text h3 {
  margin: 8px 0 12px;
  font-size: 18px;
}
.empty-text p {
  max-width: 640px;
  margin: 0 auto;
  font-size: 13px;
  line-height: 1.6;
  color: #909399;
}
.empty-text code {
  background: var(--el-fill-color);
  padding: 2px 6px;
  border-radius: 4px;
}
.preview-area {
  opacity: 0.55;
  pointer-events: none;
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
  margin: 8px 0 0;
  color: var(--el-text-color-primary);
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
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
