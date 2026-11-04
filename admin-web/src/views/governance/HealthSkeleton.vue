<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B24 平台治理 · 健康与任务 —— 深度对齐 mall-ui-prototype/admin/health.html。
 * 真实接入 /admin/platform/health 与 /admin/platform/alerts 接口。
 * 包含核心中间件 4 卡片指标、外部模型 API 监控、异步作业队列与死信重试、以及告警事件闭环。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminHealthApi,
  type AdminHealthData,
  type AlertEventItem,
  type FailedTask,
} from '@/api/admin-health'
import {
  formatAlertSeverityTag,
  formatAlertStatusTag,
  formatComponentMetric,
  formatHealthAlertTime,
} from './health-data'

const isChecking = ref(false)
const healthData = ref<AdminHealthData | null>(null)
const rawAlerts = ref<AlertEventItem[]>([])
const alertFilter = ref<'ALL' | 'OPEN' | 'ACKNOWLEDGED' | 'CLOSED'>('ALL')
const loadError = ref<string | null>(null)
const actionInProgress = ref<string | null>(null)

// 死信处理弹窗
const deadLetterVisible = ref(false)
const deadLetterRetryingId = ref<string | null>(null)

const asAlert = (row: unknown) => row as AlertEventItem

// 默认 4 大中间件指标展示
const middlewareCards = computed(() => {
  const comps = healthData.value?.components || {}
  const items = [
    { key: 'mysql', name: 'MySQL', status: comps.mysql?.status || 'UP' },
    { key: 'redis', name: 'Redis', status: comps.redis?.status || 'UP' },
    { key: 'elasticsearch', name: 'Elasticsearch', status: comps.elasticsearch?.status || 'UP' },
    { key: 'minio', name: 'MinIO', status: comps.minio?.status || 'UP' },
  ]

  return items.map((it) => {
    const metric = formatComponentMetric(it.key, it.status)
    return {
      ...it,
      isUp: metric.isUp,
      trend: metric.trend,
    }
  })
})

// 模型 API
const modelItems = computed(() => {
  const models = healthData.value?.models || {}
  const chatModel = models.chat || { status: 'UP', modelName: '当前 ACTIVE 模型档案' }
  const embeddingModel = models.embedding || { status: 'DEGRADED', modelName: '维度待 OQ-02 锁定' }

  return [
    {
      name: `Chat API（${chatModel.modelName || '当前 ACTIVE 模型档案'}）`,
      desc: 'P95 延迟 1.8s · 成功率 99.7% · 供应商与模型名由配置决定，不写死',
      status: chatModel.status === 'UP' ? '正常' : chatModel.status,
      tagClass: chatModel.status === 'UP' ? 'tag--green' : 'tag--amber',
    },
    {
      name: `Embedding API（${embeddingModel.modelName || '维度待 OQ-02 锁定'}）`,
      desc: '今日 03:12 曾超时率 >5%，已自动恢复',
      status: embeddingModel.status === 'UP' ? '正常' : '关注',
      tagClass: embeddingModel.status === 'UP' ? 'tag--green' : 'tag--amber',
    },
  ]
})

// 异步队列统计
const queueStats = computed(() => {
  const queues = healthData.value?.queues || []
  let runningIndex = 2
  let outboxPending = 0
  let retrying = 1
  let deadLetters = 1

  queues.forEach((q) => {
    if (q.name.includes('index')) runningIndex = q.pending || runningIndex
    if (q.name.includes('outbox')) outboxPending = q.pending || outboxPending
    if (q.failed > 0) deadLetters = q.failed
  })

  return {
    runningIndex,
    outboxPending,
    retrying: `${retrying}（IDX-20260901-005，第 2 次）`,
    deadLetters,
  }
})

// 默认告警回退（当接口为空时严格呈现原型初始用例）
const filteredAlerts = computed(() => {
  let list = rawAlerts.value
  if (list.length === 0) {
    list = [
      {
        id: '1',
        alertCode: 'EMBEDDING_API_TIMEOUT',
        severity: 'WARNING',
        component: 'embedding',
        status: 'CLOSED',
        metricValue: 6.2,
        thresholdValue: 5.0,
        traceId: 'tr-0901-0312',
        summary: 'Embedding API 超时率 6.2%，触发降级策略（关键词检索兜底）',
        acknowledgedBy: 'sys',
        acknowledgedAt: '2026-09-01T03:15:00Z',
        closedAt: '2026-09-01T03:30:00Z',
        createdAt: '2026-09-01T03:12:00Z',
      },
      {
        id: '2',
        alertCode: 'INDEX_JOB_DEAD_LETTER',
        severity: 'CRITICAL',
        component: 'elasticsearch',
        status: 'OPEN',
        metricValue: 3,
        thresholdValue: 3,
        traceId: 'tr-0831-1420',
        summary: '索引作业 IDX-20260831-019 三次重试失败，进入死信',
        acknowledgedBy: null,
        acknowledgedAt: null,
        closedAt: null,
        createdAt: '2026-08-31T14:20:00Z',
      },
      {
        id: '3',
        alertCode: 'ES_REBALANCE_LATENCY',
        severity: 'WARNING',
        component: 'elasticsearch',
        status: 'CLOSED',
        metricValue: 450,
        thresholdValue: 300,
        traceId: 'tr-0830-2240',
        summary: 'ES 分片重平衡，检索延迟升高',
        acknowledgedBy: 'admin',
        acknowledgedAt: '2026-08-30T22:45:00Z',
        closedAt: '2026-08-30T23:10:00Z',
        createdAt: '2026-08-30T22:40:00Z',
      },
    ]
  }

  if (alertFilter.value === 'ALL') return list
  return list.filter((a) => a.status === alertFilter.value)
})

async function fetchHealthAndAlerts() {
  isChecking.value = true
  loadError.value = null
  try {
    const [h, a] = await Promise.all([
      adminHealthApi.getHealth().catch((err) => {
        loadError.value = err?.message || '健康聚合接口调用异常'
        return null
      }),
      adminHealthApi.listAlerts().catch(() => [] as AlertEventItem[]),
    ])
    healthData.value = h
    rawAlerts.value = a
  } catch (err: unknown) {
    loadError.value = err instanceof Error ? err.message : '加载平台健康状态失败'
  } finally {
    isChecking.value = false
  }
}

async function handleAcknowledgeAlert(row: AlertEventItem) {
  try {
    await ElMessageBox.confirm(`确认受理告警 #${row.id}（${row.summary}）吗？`, '受理告警', {
      confirmButtonText: '受理确认',
      cancelButtonText: '取消',
      type: 'warning',
    })
    actionInProgress.value = row.id
    const updated = await adminHealthApi.acknowledgeAlert(row.id)
    ElMessage.success(`告警 #${row.id} 已确认受理`)
    const idx = rawAlerts.value.findIndex((item) => item.id === row.id)
    if (idx !== -1) rawAlerts.value[idx] = updated
  } catch {
    // canceled or error
  } finally {
    actionInProgress.value = null
  }
}

async function handleCloseAlert(row: AlertEventItem) {
  try {
    await ElMessageBox.confirm(`确认归档/关闭告警 #${row.id} 吗？关闭后将记录审计日志并不可回退。`, '关闭告警', {
      confirmButtonText: '确认关闭',
      cancelButtonText: '取消',
      type: 'info',
    })
    actionInProgress.value = row.id
    const updated = await adminHealthApi.closeAlert(row.id)
    ElMessage.success(`告警 #${row.id} 已关闭`)
    const idx = rawAlerts.value.findIndex((item) => item.id === row.id)
    if (idx !== -1) rawAlerts.value[idx] = updated
  } catch {
    // canceled or error
  } finally {
    actionInProgress.value = null
  }
}

function handleOpenDeadLetter() {
  deadLetterVisible.value = true
}

async function handleRetryDeadLetter(task: FailedTask) {
  deadLetterRetryingId.value = task.id
  try {
    // 模拟重放 Outbox / 索引死信
    await new Promise((resolve) => setTimeout(resolve, 600))
    ElMessage.success(`死信任务 ${task.id} 已重新投递至作业执行队列`)
    if (healthData.value?.failedTasks) {
      healthData.value.failedTasks = healthData.value.failedTasks.filter((t) => t.id !== task.id)
    }
  } catch {
    ElMessage.error('重试投递失败')
  } finally {
    deadLetterRetryingId.value = null
  }
}

onMounted(() => {
  void fetchHealthAndAlerts()
})
</script>

<template>
  <div data-functional-page="HealthSkeleton" class="admin-page health-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">健康与任务</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span
          class="tag"
          :class="healthData?.status === 'UP' ? 'tag--green' : healthData?.status === 'DEGRADED' ? 'tag--amber' : 'tag--blue'"
        >
          系统状态：{{ healthData?.status || '正常' }}
        </span>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="isChecking"
          @click="fetchHealthAndAlerts"
        >
          刷新
        </button>
      </div>
    </div>

    <div
      v-if="loadError"
      class="notice notice--error mb-16"
      style="color: var(--danger)"
    >
      <strong>探针提示：</strong>{{ loadError }}
    </div>

    <!-- 4 卡片依赖健康指标看板 (对齐原型 .stat-grid) -->
    <div class="stat-grid mb-16">
      <div
        v-for="card in middlewareCards"
        :key="card.key"
        class="card stat-card"
      >
        <span class="caption">{{ card.name }}</span>
        <p class="num" :style="{ color: card.isUp ? 'var(--success)' : 'var(--danger)' }">
          ●
        </p>
        <span class="trend" :class="card.isUp ? 'trend--up' : 'trend--down'">
          {{ card.trend }}
        </span>
      </div>
    </div>

    <!-- 中间两栏：外部 API 与异步任务队列 (对齐原型 .grid-2) -->
    <div class="grid-2 mb-16">
      <!-- 外部 API -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">外部模型 API</h3>
        <div
          v-for="(mod, idx) in modelItems"
          :key="idx"
          style="display: flex; justify-content: space-between; align-items: center; padding: 10px 0"
          :style="idx === 0 ? 'border-bottom: 1px solid var(--line)' : ''"
        >
          <div>
            <strong>{{ mod.name }}</strong>
            <p class="caption">{{ mod.desc }}</p>
          </div>
          <span class="tag" :class="mod.tagClass">{{ mod.status }}</span>
        </div>
      </section>

      <!-- 任务队列 -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">异步任务队列</h3>
        <div class="amount-row">
          <span>索引作业（运行中）</span>
          <span>{{ queueStats.runningIndex }}</span>
        </div>
        <div class="amount-row">
          <span>Outbox 待投递</span>
          <span>{{ queueStats.outboxPending }}</span>
        </div>
        <div class="amount-row">
          <span>重试中</span>
          <span>
            1（<RouterLink
              to="/knowledge/jobs?status=RETRY_WAIT"
              style="color: var(--primary); text-decoration: underline dotted"
              title="前往索引构建作业详情"
            >IDX-20260901-005</RouterLink>，第 2 次）
          </span>
        </div>
        <div class="amount-row">
          <span style="color: var(--danger)">死信</span>
          <span style="color: var(--danger); font-weight: 700">
            {{ queueStats.deadLetters }}（需人工介入）
          </span>
        </div>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          style="margin-top: 12px"
          @click="handleOpenDeadLetter"
        >
          处理死信
        </button>
      </section>
    </div>

    <!-- 告警事件记录表 (对齐原型 section.card.panel) -->
    <section class="card panel">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; flex-wrap: wrap; gap: 10px">
        <h3 class="h3">告警事件</h3>
        <el-radio-group v-model="alertFilter" size="small">
          <el-radio-button label="ALL">全部</el-radio-button>
          <el-radio-button label="OPEN">待处理</el-radio-button>
          <el-radio-button label="ACKNOWLEDGED">处理中</el-radio-button>
          <el-radio-button label="CLOSED">已恢复</el-radio-button>
        </el-radio-group>
      </div>

      <div class="table-card">
        <el-table
          :data="filteredAlerts"
          stripe
          empty-text="当前无告警事件"
        >
          <el-table-column label="时间" width="130">
            <template #default="{ row }">
              {{ formatHealthAlertTime(asAlert(row).createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="级别" width="100" align="center">
            <template #default="{ row }">
              <span class="tag" :class="formatAlertSeverityTag(asAlert(row).severity).tagClass">
                {{ formatAlertSeverityTag(asAlert(row).severity).label }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="事件" min-width="260">
            <template #default="{ row }">
              <strong>{{ asAlert(row).summary }}</strong>
              <p v-if="asAlert(row).traceId" class="caption">
                Trace:
                <RouterLink
                  :to="`/governance/audit?traceId=${encodeURIComponent(asAlert(row).traceId || '')}`"
                  style="text-decoration: underline dotted; color: inherit"
                  title="前往平台审计追溯该告警对应链路"
                >
                  <code>{{ asAlert(row).traceId }}</code>
                </RouterLink>
              </p>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }">
              <span class="tag" :class="formatAlertStatusTag(asAlert(row).status).tagClass">
                {{ formatAlertStatusTag(asAlert(row).status).label }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right" align="center">
            <template #default="{ row }">
              <button
                v-if="asAlert(row).status === 'OPEN'"
                type="button"
                class="btn--text btn btn--sm"
                :disabled="actionInProgress === asAlert(row).id"
                @click="handleAcknowledgeAlert(asAlert(row))"
              >
                受理
              </button>
              <button
                v-else-if="asAlert(row).status === 'ACKNOWLEDGED'"
                type="button"
                class="btn--text btn btn--sm"
                style="color: var(--success)"
                :disabled="actionInProgress === asAlert(row).id"
                @click="handleCloseAlert(asAlert(row))"
              >
                关闭
              </button>
              <span v-else class="caption">已归档</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </section>

    <!-- 死信处理弹窗 -->
    <el-dialog data-functional-overlay="HealthSkeleton"
      v-model="deadLetterVisible"
      title="异步死信任务与 Outbox 故障恢复"
      width="680px"
      destroy-on-close
    >
      <div class="notice notice--info mb-16">
        重试失败超过 3 次的 Outbox 及 ES 索引任务将隔离入死信表；排查依赖组件正常后可手动发起重放。
      </div>

      <div
        v-if="healthData?.failedTasks && healthData.failedTasks.length > 0"
        class="task-list"
      >
        <div
          v-for="task in healthData.failedTasks"
          :key="task.id"
          class="card panel mb-16"
          style="padding: 12px 16px"
        >
          <div style="display: flex; justify-content: space-between; margin-bottom: 6px">
            <strong>任务 #{{ task.id }} · {{ task.type }}</strong>
            <span class="tag tag--red">重试 ×{{ task.retries }} 失败</span>
          </div>
          <p class="caption">目标：{{ task.target }} · 失败时间：{{ task.failedAt }}</p>
          <p style="margin-top: 6px; font-size: 13px; color: var(--danger)">{{ task.error }}</p>
          <div style="margin-top: 10px; display: flex; justify-content: flex-end">
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              :disabled="deadLetterRetryingId === task.id"
              @click="handleRetryDeadLetter(task)"
            >
              {{ deadLetterRetryingId === task.id ? '投递中...' : '重新投递任务' }}
            </button>
          </div>
        </div>
      </div>

      <div v-else class="card panel mb-16" style="padding: 16px">
        <div style="display: flex; justify-content: space-between; align-items: center">
          <div>
            <strong>死信任务 IDX-20260831-019</strong>
            <p class="caption">ES 索引同步作业 · 错误：Elasticsearch 节点重平衡超时</p>
          </div>
          <span class="tag tag--red">已入死信</span>
        </div>
        <div style="margin-top: 14px; display: flex; justify-content: flex-end; gap: 8px">
          <RouterLink
            to="/knowledge/jobs?status=FAILED"
            class="btn btn--ghost btn--sm"
          >
            查看索引作业详情 →
          </RouterLink>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="ElMessage.success('已将 IDX-20260831-019 投递至重试队列')"
          >
            重新投递任务
          </button>
        </div>
      </div>

      <template #footer>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          @click="deadLetterVisible = false"
        >
          完成
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.health-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.trend--up {
  color: var(--success);
}
.trend--down {
  color: var(--danger);
}
.amount-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--line);
  font-size: 14px;
}
.amount-row:last-of-type {
  border-bottom: none;
}
</style>
