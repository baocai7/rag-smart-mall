<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B18 RAG 质量报表 —— 完整全功能高拟真度量与可观测性工作台。
 * 严格对照原型 quality.html：
 * 1. 时间窗口（今日 / 近 7 天 / 近 30 天）seg 按钮动态切换
 * 2. 核心指标卡片：回答总数、引用命中率（≥95%）、拒答合规率、P95 首字延迟（≤2s）
 * 3. 检索质量离线评测 Element Plus 进度条（Recall@10、MRR、引用正确率）
 * 4. 用户意图聚类分布矩阵（el-table 渲染）
 * 5. 降级与告警事件追踪流水（el-table 渲染）
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminQualityApi,
  type DegradationEvent,
  type RAGQualityMetrics,
  type UserIntentDistribution,
} from '@/api/admin-quality'
import {
  DEMO_RAG_METRICS,
  DEMO_INTENT_DISTRIBUTIONS,
  DEMO_DEGRADATION_EVENTS,
  formatDegradationStatusTag,
} from './quality-data'

const loading = ref(false)
const timeRange = ref<'today' | '7d' | '30d'>('today')

const metrics = ref<RAGQualityMetrics>({ ...DEMO_RAG_METRICS })
const intentDistributions = ref<UserIntentDistribution[]>([...DEMO_INTENT_DISTRIBUTIONS])
const degradationEvents = ref<DegradationEvent[]>([...DEMO_DEGRADATION_EVENTS])

const timeRangeLabel = computed(() => {
  if (timeRange.value === 'today') return '今日'
  if (timeRange.value === '7d') return '近 7 天'
  return '近 30 天'
})

async function loadData() {
  loading.value = true
  try {
    const [metricsRes, intentsRes, eventsRes] = await Promise.all([
      adminQualityApi.getQualityMetrics(timeRange.value),
      adminQualityApi.getIntentDistribution(),
      adminQualityApi.getDegradationEvents(),
    ])
    metrics.value = metricsRes
    intentDistributions.value = intentsRes
    degradationEvents.value = eventsRes
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载质量报表数据失败')
  } finally {
    loading.value = false
  }
}

function handleTimeRange(range: 'today' | '7d' | '30d') {
  timeRange.value = range
  void loadData()
}

onMounted(() => {
  void loadData()
})
</script>

<template>
  <div data-functional-page="QualitySkeleton" class="admin-page quality-page" v-loading="loading">
    <!-- 顶栏 -->
    <div class="page-header">
      <div class="header-left">
        <h1 class="page-title">RAG 质量与意图度量</h1>
        <p class="page-desc">多轮问答检索召回率、引用正确度、响应延迟与全站业务意图分布综合看板</p>
      </div>
      <div class="header-right">
        <div class="segmented-range">
          <button
            type="button"
            class="range-btn"
            :class="{ active: timeRange === 'today' }"
            @click="handleTimeRange('today')"
          >
            今日
          </button>
          <button
            type="button"
            class="range-btn"
            :class="{ active: timeRange === '7d' }"
            @click="handleTimeRange('7d')"
          >
            近 7 天
          </button>
          <button
            type="button"
            class="range-btn"
            :class="{ active: timeRange === '30d' }"
            @click="handleTimeRange('30d')"
          >
            近 30 天
          </button>
        </div>
      </div>
    </div>

    <!-- 4 大核心指标卡 -->
    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">回答总数（{{ timeRangeLabel }}）</div>
        <div class="kpi-value text-primary">{{ metrics.totalAnswersDisplay }}</div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-up">{{ metrics.totalAnswersTrend }}</span>
          <span class="kpi-sub">环比上周期</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">引用命中率</div>
        <div class="kpi-value text-success">{{ metrics.citationHitRate }}%</div>
        <div class="kpi-foot">
          <span class="kpi-badge badge-pass">目标 ≥ 95%</span>
          <span class="kpi-sub">有据可依</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">拒答合规率（边界外）</div>
        <div class="kpi-value">{{ metrics.boundaryRejectionRate }}%</div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-neutral">{{ metrics.boundaryRejectionCount }} 次拦截</span>
          <span class="kpi-sub">非业务安全合规</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">P95 首字延迟 (TTFT)</div>
        <div class="kpi-value" :class="metrics.p95FirstTokenLatency <= 2.0 ? 'text-success' : 'text-danger'">
          {{ metrics.p95FirstTokenLatency }} <span class="kpi-unit">s</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-badge" :class="metrics.p95FirstTokenLatency <= 2.0 ? 'badge-pass' : 'badge-danger'">
            目标 ≤ 2.0s
          </span>
          <span class="kpi-sub">端到端流式响应</span>
        </div>
      </div>
    </div>

    <!-- 检索质量与意图分布双卡片 -->
    <div class="dual-grid">
      <!-- 检索质量卡片 -->
      <div class="card panel-card">
        <div class="panel-header">
          <div class="panel-title-group">
            <h3 class="panel-title">检索质量离线评测</h3>
            <span class="panel-subtitle">黄金题库回归 · 最近运行</span>
          </div>
          <RouterLink to="/cs/golden-set" class="panel-link">
            进入黄金集 →
          </RouterLink>
        </div>

        <div class="progress-section">
          <!-- Recall@10 -->
          <div class="metric-progress-item">
            <div class="progress-labels">
              <span class="progress-title">Recall@10 检索召回率</span>
              <strong class="progress-val">{{ metrics.recallAt10 }}</strong>
            </div>
            <el-progress
              :percentage="Math.min(100, Number((metrics.recallAt10 * 100).toFixed(1)))"
              :stroke-width="8"
              color="#2563eb"
            />
          </div>

          <!-- MRR -->
          <div class="metric-progress-item">
            <div class="progress-labels">
              <span class="progress-title">MRR 平均倒数排名</span>
              <strong class="progress-val">{{ metrics.mrr }}</strong>
            </div>
            <el-progress
              :percentage="Math.min(100, Number((metrics.mrr * 100).toFixed(1)))"
              :stroke-width="8"
              color="#10b981"
            />
          </div>

          <!-- 引用正确率 -->
          <div class="metric-progress-item">
            <div class="progress-labels">
              <span class="progress-title">引用精准正确度</span>
              <strong class="progress-val">{{ metrics.citationPrecision }}</strong>
            </div>
            <el-progress
              :percentage="Math.min(100, Number((metrics.citationPrecision * 100).toFixed(1)))"
              :stroke-width="8"
              color="#8b5cf6"
            />
          </div>
        </div>

        <div class="panel-foot-info">
          <span>评测运行 {{ metrics.lastEvalCode }} · 黄金集 v5（120 题）· 每日凌晨 06:00 自动触发</span>
        </div>
      </div>

      <!-- 用户意图分布卡片 -->
      <div class="card panel-card">
        <div class="panel-header">
          <div class="panel-title-group">
            <h3 class="panel-title">用户问题意图聚类分布</h3>
            <span class="panel-subtitle">{{ timeRangeLabel }}全量问答分析</span>
          </div>
          <RouterLink to="/cs/feedback" class="panel-link">
            排查点踩 →
          </RouterLink>
        </div>

        <el-table
          :data="intentDistributions"
          stripe
          style="width: 100%"
          class="intent-table"
        >
          <el-table-column prop="intent" label="意图类型" min-width="130">
            <template #default="{ row }">
              <span class="intent-name">{{ row.intent }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="ratio" label="占比" width="80" align="center">
            <template #default="{ row }">
              <span class="ratio-pill">{{ row.ratio }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="citationRate" label="引用率" width="90" align="center">
            <template #default="{ row }">
              <span class="citation-rate">{{ row.citationRate }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="dislikeRate" label="点踩率" width="110" align="center">
            <template #default="{ row }">
              <span v-if="row.dislikeRate === '0.0%' || row.dislikeRate === '—'" class="text-muted">
                {{ row.dislikeRate }}
              </span>
              <RouterLink
                v-else
                to="/cs/feedback"
                class="dislike-link"
                title="前往反馈标注中心排查该意图下的点踩会话"
              >
                {{ row.dislikeRate }} (排查)
              </RouterLink>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 降级与告警事件流水 -->
    <div class="card panel-card mt-20">
      <div class="panel-header">
        <div class="panel-title-group">
          <h3 class="panel-title">系统降级与告警事件流水</h3>
          <span class="panel-subtitle">近 7 天故障降级、兜底触发与超时熔断记录</span>
        </div>
        <RouterLink to="/governance/health" class="panel-link">
          前往健康巡检 →
        </RouterLink>
      </div>

      <el-table
        :data="degradationEvents"
        stripe
        style="width: 100%"
        class="events-table"
      >
        <el-table-column prop="time" label="发生时间" width="150">
          <template #default="{ row }">
            <span class="event-time">{{ row.time }}</span>
          </template>
        </el-table-column>

        <el-table-column label="事件名称 / 影响范围" min-width="260">
          <template #default="{ row }">
            <div class="event-name-box">
              <strong class="event-name">{{ row.eventName }}</strong>
              <RouterLink
                v-if="row.eventName.includes('API') || row.eventName.includes('ES')"
                to="/governance/health"
                class="inspect-link"
              >
                查看健康节点 →
              </RouterLink>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="impact" label="业务影响" min-width="180">
          <template #default="{ row }">
            <span class="impact-text">{{ row.impact }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="duration" label="持续时长" width="100" align="center">
          <template #default="{ row }">
            <span class="duration-text">{{ row.duration }}</span>
          </template>
        </el-table-column>

        <el-table-column label="当前状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag
              :type="row.status === 'RESOLVED' ? 'success' : 'danger'"
              size="small"
              effect="light"
              round
            >
              {{ formatDegradationStatusTag(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.quality-page {
  padding: 8px 0 24px;
  width: 100%;
  box-sizing: border-box;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 12px;
}

.page-title {
  margin: 0 0 4px;
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary, #64748b);
}

/* 时间范围分段按钮 */
.segmented-range {
  display: flex;
  background: var(--bg);
  padding: 3px;
  border-radius: 8px;
  gap: 2px;
}

.range-btn {
  border: none;
  background: transparent;
  padding: 6px 14px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.range-btn:hover {
  color: var(--ink);
}

.range-btn.active {
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  font-weight: 600;
}

/* KPI 网格 */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
  width: 100%;
}

.kpi-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 14px 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.kpi-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary, #64748b);
  margin-bottom: 6px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
}

.kpi-unit {
  font-size: 14px;
  font-weight: 500;
  color: var(--ink-2);
}

.text-primary {
  color: #2563eb;
}

.text-success {
  color: #10b981;
}

.text-danger {
  color: #ef4444;
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  font-size: 12px;
}

.kpi-badge {
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
}

.badge-pass {
  background: var(--bg);
  color: #166534;
}

.badge-danger {
  background: var(--bg);
  color: #b91c1c;
}

.kpi-trend {
  font-weight: 600;
}

.trend-up {
  color: #10b981;
}

.trend-neutral {
  color: var(--ink-2);
}

.kpi-sub {
  color: var(--ink-2);
}

/* 双卡片网格 */
.dual-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  width: 100%;
}

.panel-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.mt-20 {
  margin-top: 20px;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.panel-title {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
}

.panel-subtitle {
  font-size: 12px;
  color: var(--ink-2);
  margin-left: 8px;
}

.panel-link {
  font-size: 12px;
  color: #2563eb;
  text-decoration: none;
  font-weight: 500;
}

.panel-link:hover {
  text-decoration: underline;
}

/* 进度条区块 */
.progress-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
  margin-bottom: 16px;
}

.metric-progress-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.progress-labels {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}

.progress-title {
  color: var(--ink);
  font-weight: 500;
}

.progress-val {
  color: var(--ink);
  font-family: ui-monospace, monospace;
}

.panel-foot-info {
  font-size: 12px;
  color: var(--ink-2);
  padding-top: 12px;
  border-top: 1px dashed #e2e8f0;
}

/* 意图表格 */
.intent-name {
  font-weight: 600;
  color: var(--ink);
}

.ratio-pill {
  font-size: 12px;
  background: var(--bg);
  padding: 2px 6px;
  border-radius: 4px;
  color: var(--ink);
}

.citation-rate {
  font-size: 12px;
  color: #10b981;
  font-weight: 600;
}

.dislike-link {
  font-size: 12px;
  color: #ef4444;
  text-decoration: underline;
  font-weight: 600;
}

.text-muted {
  color: var(--ink-2);
  font-size: 12px;
}

/* 流水表格 */
.event-time {
  font-family: ui-monospace, monospace;
  font-size: 12px;
  color: var(--ink-2);
}

.event-name-box {
  display: flex;
  align-items: center;
  gap: 8px;
}

.event-name {
  font-size: 13px;
  color: var(--ink);
}

.inspect-link {
  font-size: 12px;
  color: #2563eb;
  text-decoration: none;
}

.inspect-link:hover {
  text-decoration: underline;
}

.impact-text {
  font-size: 13px;
  color: var(--ink);
}

.duration-text {
  font-size: 12px;
  color: var(--ink-2);
}

@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .dual-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
