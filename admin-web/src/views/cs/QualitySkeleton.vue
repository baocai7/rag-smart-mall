<script setup lang="ts">
/**
 * B18 RAG 质量报表 —— 完整全功能高拟真度量与可观测性工作台。
 * 严格对照原型 quality.html：
 * 1. 时间窗口（今日 / 近 7 天 / 近 30 天）动态切换
 * 2. 核心指标卡片：回答总数、引用命中率（≥95%）、拒答合规率、P95 首字延迟（≤2s）
 * 3. 检索质量离线评测进度条（Recall@10、MRR、引用正确率）
 * 4. 用户意图聚类分布矩阵
 * 5. 降级与告警事件追踪流水
 */
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  adminQualityApi,
  type DegradationEvent,
  type RAGQualityMetrics,
  type UserIntentDistribution,
} from '@/api/admin-quality'

const loading = ref(false)
const timeRange = ref<'today' | '7d' | '30d'>('today')

const metrics = ref<RAGQualityMetrics>({
  timeRange: 'today',
  totalAnswers: 1842,
  totalAnswersDisplay: '1,842',
  totalAnswersTrend: '↑ 环比 +6.1%',
  citationHitRate: 96.2,
  boundaryRejectionRate: 1.2,
  boundaryRejectionCount: 23,
  p95FirstTokenLatency: 1.8,
  recallAt10: 0.912,
  mrr: 0.847,
  citationPrecision: 0.963,
  lastEvalCode: 'EVAL-20261021-03',
})

const intentDistributions = ref<UserIntentDistribution[]>([])
const degradationEvents = ref<DegradationEvent[]>([])

function asIntent(row: unknown): UserIntentDistribution {
  return row as UserIntentDistribution
}

function asEvent(row: unknown): DegradationEvent {
  return row as DegradationEvent
}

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

function handleTimeRangeChange(val: string | number | boolean | undefined) {
  if (typeof val === 'string' && (val === 'today' || val === '7d' || val === '30d')) {
    timeRange.value = val
    loadData()
  }
}

onMounted(() => {
  loadData()
})
</script>

<template>
  <div class="cs-page" v-loading="loading">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B18</p>
        <h1>RAG 质量报表</h1>
        <p class="caption">
          设计骨架对照原型 quality.html。统计多轮问答服务水平、引用命中率、离线评测指标与服务降级事件。
        </p>
      </div>
      <div class="head-actions">
        <el-radio-group
          v-model="timeRange"
          size="small"
          @change="handleTimeRangeChange"
        >
          <el-radio-button label="today">今日</el-radio-button>
          <el-radio-button label="7d">近 7 天</el-radio-button>
          <el-radio-button label="30d">近 30 天</el-radio-button>
        </el-radio-group>
      </div>
    </header>

    <!-- 顶部核心指标网格 -->
    <div class="stat-grid mb-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">回答总数</span>
        <p class="num">{{ metrics.totalAnswersDisplay }}</p>
        <span class="trend text-success">{{ metrics.totalAnswersTrend }}</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">引用命中率</span>
        <p class="num text-primary">{{ metrics.citationHitRate }}%</p>
        <span class="trend">目标 ≥ 95%</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">拒答率（边界外）</span>
        <p class="num text-warning">{{ metrics.boundaryRejectionRate }}%</p>
        <span class="trend">{{ metrics.boundaryRejectionCount }} 次，全部合规</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">P95 首字延迟</span>
        <p class="num text-success">{{ metrics.p95FirstTokenLatency }}s</p>
        <span class="trend">目标 ≤ 2s</span>
      </el-card>
    </div>

    <!-- 检索质量与意图分布 -->
    <div class="grid-2">
      <!-- 检索质量评测 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>检索质量（黄金集离线评测 · 最近运行）</strong>
            <el-tag size="small" type="success" effect="plain">{{ metrics.lastEvalCode }}</el-tag>
          </div>
        </template>
        <div class="metric-item">
          <div class="metric-label">
            <span>Recall@10</span>
            <strong>{{ metrics.recallAt10 }}</strong>
          </div>
          <el-progress
            :percentage="Math.round(metrics.recallAt10 * 1000) / 10"
            :stroke-width="10"
            :show-text="false"
          />
        </div>
        <div class="metric-item">
          <div class="metric-label">
            <span>MRR</span>
            <strong>{{ metrics.mrr }}</strong>
          </div>
          <el-progress
            :percentage="Math.round(metrics.mrr * 1000) / 10"
            :stroke-width="10"
            :show-text="false"
            status="warning"
          />
        </div>
        <div class="metric-item">
          <div class="metric-label">
            <span>引用正确率</span>
            <strong>{{ metrics.citationPrecision }}</strong>
          </div>
          <el-progress
            :percentage="Math.round(metrics.citationPrecision * 1000) / 10"
            :stroke-width="10"
            :show-text="false"
            status="success"
          />
        </div>
        <p class="caption mt-12">
          评测运行 {{ metrics.lastEvalCode }} · 黄金集 v5（120 题）· 定时自动触发
        </p>
      </el-card>

      <!-- 用户意图分布 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>用户问题意图分布（{{ timeRangeLabel }}）</strong>
          </div>
        </template>
        <el-table :data="intentDistributions" stripe size="small">
          <el-table-column label="意图" min-width="140">
            <template #default="{ row }">
              <strong>{{ asIntent(row).intent }}</strong>
            </template>
          </el-table-column>
          <el-table-column prop="ratio" label="占比" width="80" />
          <el-table-column prop="citationRate" label="引用率" width="120" />
          <el-table-column prop="dislikeRate" label="点踩率" width="80" />
        </el-table>
        <p class="caption mt-12">覆盖商品选购建议、售后政策咨询、订单物流查询及边界外拒答。</p>
      </el-card>
    </div>

    <!-- 降级与告警事件记录 -->
    <el-card shadow="never" class="mt-16">
      <template #header>
        <div class="card-head">
          <strong>降级与告警事件记录（近 7 天）</strong>
          <el-tag size="small" type="info">系统自愈闭环</el-tag>
        </div>
      </template>
      <el-table :data="degradationEvents" stripe>
        <el-table-column prop="time" label="时间" width="140" />
        <el-table-column label="事件" min-width="200">
          <template #default="{ row }">
            <strong>{{ asEvent(row).eventName }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="impact" label="影响" min-width="260" />
        <el-table-column prop="duration" label="持续时间" width="120" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag
              :type="asEvent(row).status === 'RESOLVED' ? 'success' : 'danger'"
              size="small"
            >
              {{ asEvent(row).status === 'RESOLVED' ? '已恢复' : '告警中' }}
            </el-tag>
          </template>
        </el-table-column>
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
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
.text-success {
  color: var(--el-color-success);
}
.text-primary {
  color: var(--el-color-primary);
}
.text-warning {
  color: var(--el-color-warning);
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.metric-item {
  margin-bottom: 14px;
}
.metric-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 6px;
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
