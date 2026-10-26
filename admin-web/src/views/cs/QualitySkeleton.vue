<script setup lang="ts">
/**
 * B18 RAG 质量报表 —— 完整全功能高拟真度量与可观测性工作台。
 * 严格对照原型 quality.html：
 * 1. 时间窗口（今日 / 近 7 天 / 近 30 天）seg 按钮动态切换
 * 2. 核心指标卡片：回答总数、引用命中率（≥95%）、拒答合规率、P95 首字延迟（≤2s）
 * 3. 检索质量离线评测原生 progress 进度条（Recall@10、MRR、引用正确率）
 * 4. 用户意图聚类分布矩阵
 * 5. 降级与告警事件追踪流水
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
  formatProgressWidth,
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
  <div class="admin-page quality-page" v-loading="loading">
    <!-- 顶栏（严格对齐原型 admin-top 与 .seg 时间切换） -->
    <div class="admin-top">
      <div>
        <span class="micro">客服与质量 · B18</span>
        <h1 class="h1">RAG 质量报表</h1>
      </div>
      <div class="seg">
        <button
          type="button"
          :class="{ active: timeRange === 'today' }"
          @click="handleTimeRange('today')"
        >
          今日
        </button>
        <button
          type="button"
          :class="{ active: timeRange === '7d' }"
          @click="handleTimeRange('7d')"
        >
          近 7 天
        </button>
        <button
          type="button"
          :class="{ active: timeRange === '30d' }"
          @click="handleTimeRange('30d')"
        >
          近 30 天
        </button>
      </div>
    </div>

    <!-- 4 大核心指标卡（严格对照原型） -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">回答总数</span>
        <p class="num">{{ metrics.totalAnswersDisplay }}</p>
        <span class="trend trend--up">{{ metrics.totalAnswersTrend }}</span>
      </div>

      <div class="card stat-card">
        <span class="caption">引用命中率</span>
        <p class="num">{{ metrics.citationHitRate }}%</p>
        <span class="trend trend--up">目标 ≥ 95%</span>
      </div>

      <div class="card stat-card">
        <span class="caption">拒答率（边界外）</span>
        <p class="num">{{ metrics.boundaryRejectionRate }}%</p>
        <span class="trend trend--up">{{ metrics.boundaryRejectionCount }} 次，全部合规</span>
      </div>

      <div class="card stat-card">
        <span class="caption">P95 首字延迟</span>
        <p class="num">{{ metrics.p95FirstTokenLatency }}s</p>
        <span class="trend trend--down">目标 ≤ 2s</span>
      </div>
    </div>

    <!-- 检索质量与问题分布双卡片（严格对照原型） -->
    <div class="grid-2" style="grid-template-columns: 1fr 1fr; gap: 16px">
      <!-- 检索质量评测卡片 -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">检索质量（黄金集离线评测 · 最近运行）</h3>
        <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
          <span>Recall@10</span>
          <strong>{{ metrics.recallAt10 }}</strong>
        </div>
        <div class="progress" style="margin-bottom: 14px">
          <i :style="{ width: formatProgressWidth(metrics.recallAt10) }"></i>
        </div>

        <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
          <span>MRR</span>
          <strong>{{ metrics.mrr }}</strong>
        </div>
        <div class="progress" style="margin-bottom: 14px">
          <i :style="{ width: formatProgressWidth(metrics.mrr) }"></i>
        </div>

        <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
          <span>引用正确率</span>
          <strong>{{ metrics.citationPrecision }}</strong>
        </div>
        <div class="progress">
          <i :style="{ width: formatProgressWidth(metrics.citationPrecision) }"></i>
        </div>

        <div class="caption" style="margin-top: 12px; display: flex; justify-content: space-between; align-items: center">
          <span>评测运行 {{ metrics.lastEvalCode }} · 黄金集 v5（120 题）· 今天 06:00 自动触发</span>
          <RouterLink
            to="/cs/golden-set"
            class="btn--text btn btn--xs"
            title="前往黄金问题集验证基准用例"
          >
            查看黄金问题集 →
          </RouterLink>
        </div>
      </section>

      <!-- 用户问题分布卡片 -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">用户问题分布（{{ timeRangeLabel }}）</h3>
        <table class="data">
          <thead>
            <tr>
              <th>意图</th>
              <th>占比</th>
              <th>引用率</th>
              <th>点踩率</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="intentDistributions.length === 0">
              <td colspan="4" style="text-align: center; color: var(--muted, #909399)">暂无分布数据</td>
            </tr>
            <tr v-for="row in intentDistributions" :key="row.intent">
              <td><strong>{{ row.intent }}</strong></td>
              <td>{{ row.ratio }}</td>
              <td>{{ row.citationRate }}</td>
              <td>
                <span v-if="row.dislikeRate === '0.0%' || row.dislikeRate === '—'">
                  {{ row.dislikeRate }}
                </span>
                <RouterLink
                  v-else
                  to="/cs/feedback"
                  style="color: var(--danger); text-decoration: underline dotted"
                  title="前往反馈标注中心排查点踩会话"
                >
                  {{ row.dislikeRate }} (排查)
                </RouterLink>
              </td>
            </tr>
          </tbody>
        </table>
      </section>
    </div>

    <!-- 降级与告警事件面板（严格对照原型） -->
    <section class="card panel" style="margin-top: 16px">
      <h3 class="h3" style="margin-bottom: 14px">降级与告警事件（近 7 天）</h3>
      <table class="data">
        <thead>
          <tr>
            <th>时间</th>
            <th>事件</th>
            <th>影响</th>
            <th>持续</th>
            <th>状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="degradationEvents.length === 0">
            <td colspan="5" style="text-align: center; color: var(--muted, #909399)">近 7 天暂无降级与告警事件</td>
          </tr>
          <tr v-for="row in degradationEvents" :key="row.id || row.time">
            <td>{{ row.time }}</td>
            <td>
              <strong>{{ row.eventName }}</strong>
              <span v-if="row.eventName.includes('API') || row.eventName.includes('ES')" style="margin-left: 6px">
                <RouterLink
                  to="/governance/health"
                  class="btn--text btn btn--xs"
                  title="前往平台治理 · 健康与任务巡检"
                >
                  健康巡检 →
                </RouterLink>
              </span>
            </td>
            <td>{{ row.impact }}</td>
            <td>{{ row.duration }}</td>
            <td>
              <span class="tag" :class="formatDegradationStatusTag(row.status).tagClass">
                {{ formatDegradationStatusTag(row.status).label }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </section>
  </div>
</template>

<style scoped>
.quality-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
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
  margin: 8px 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary, #303133);
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
