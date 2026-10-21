<script setup lang="ts">
/**
 * B24 健康与任务 —— 对照原型 health.html。
 * 真实接入 /admin/platform/health 与 /admin/platform/alerts 接口。
 */
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminHealthApi,
  type AdminHealthData,
  type AlertEventItem,
} from '@/api/admin-health'

const isChecking = ref(false)
const healthData = ref<AdminHealthData | null>(null)
const alerts = ref<AlertEventItem[]>([])
const alertFilter = ref<'ALL' | 'OPEN' | 'ACKNOWLEDGED' | 'CLOSED'>('ALL')
const loadError = ref<string | null>(null)
const actionInProgress = ref<string | null>(null)
const asAlert = (row: unknown) => row as AlertEventItem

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
    alerts.value = a
  } catch (err: unknown) {
    loadError.value = err instanceof Error ? err.message : '加载平台健康状态失败'
  } finally {
    isChecking.value = false
  }
}

async function handleAcknowledgeAlert(row: AlertEventItem) {
  try {
    await ElMessageBox.confirm(`确认受理告警 #${row.id}（${row.alertCode}）吗？`, '受理告警', {
      confirmButtonText: '受理确认',
      cancelButtonText: '取消',
      type: 'warning',
    })
    actionInProgress.value = row.id
    const updated = await adminHealthApi.acknowledgeAlert(row.id)
    ElMessage.success(`告警 #${row.id} 已确认受理`)
    const idx = alerts.value.findIndex((item) => item.id === row.id)
    if (idx !== -1) alerts.value[idx] = updated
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
    const idx = alerts.value.findIndex((item) => item.id === row.id)
    if (idx !== -1) alerts.value[idx] = updated
  } catch {
    // canceled or error
  } finally {
    actionInProgress.value = null
  }
}

function getComponentStatus(key: string): string {
  return healthData.value?.components?.[key]?.status || 'UNKNOWN'
}

function getComponentUp(key: string): boolean | null {
  const s = getComponentStatus(key)
  if (s === 'UP') return true
  if (s === 'DOWN' || s === 'OUT_OF_SERVICE') return false
  return null
}

onMounted(() => {
  fetchHealthAndAlerts()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B24</p>
        <h1>健康与任务</h1>
        <p class="caption">
          监控核心中间件、模型 API 及异步作业队列健康；受理与关闭告警事件。
        </p>
      </div>
      <div class="head-actions">
        <el-tag
          :type="healthData?.status === 'UP' ? 'success' : healthData?.status === 'DEGRADED' ? 'warning' : 'danger'"
          size="large"
          class="mr-8"
        >
          系统状态：{{ healthData?.status || '探测中' }}
        </el-tag>
        <el-button :loading="isChecking" size="small" type="primary" plain @click="fetchHealthAndAlerts">
          刷新
        </el-button>
      </div>
    </header>

    <el-alert
      v-if="loadError"
      type="error"
      :closable="false"
      show-icon
      class="mb-16"
      title="监控状态获取受限"
      :description="loadError"
    />

    <div class="stat-grid mb-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">主应用状态</span>
        <div class="num-row">
          <span
            class="dot"
            :class="{
              'dot--up': healthData?.status === 'UP',
              'dot--down': healthData?.status === 'DOWN',
              'dot--unknown': !healthData,
            }"
          >●</span>
          <span class="status-text">{{ healthData?.status || '探测中...' }}</span>
        </div>
        <span class="trend">
          {{ healthData?.checkedAt ? `探测时间：${new Date(healthData.checkedAt).toLocaleTimeString()}` : '/admin/platform/health' }}
        </span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">MySQL 数据库</span>
        <div class="num-row">
          <span
            class="dot"
            :class="{
              'dot--up': getComponentUp('mysql') === true,
              'dot--down': getComponentUp('mysql') === false,
              'dot--unknown': getComponentUp('mysql') === null,
            }"
          >●</span>
          <span class="status-text">{{ getComponentStatus('mysql') }}</span>
        </div>
        <span class="trend">交易源与核心业务数据存储</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">Redis 缓存与限流</span>
        <div class="num-row">
          <span
            class="dot"
            :class="{
              'dot--up': getComponentUp('redis') === true,
              'dot--down': getComponentUp('redis') === false,
              'dot--unknown': getComponentUp('redis') === null,
            }"
          >●</span>
          <span class="status-text">{{ getComponentStatus('redis') }}</span>
        </div>
        <span class="trend">并发租约、限流与重放窗口</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">Elasticsearch 检索</span>
        <div class="num-row">
          <span
            class="dot"
            :class="{
              'dot--up': getComponentUp('elasticsearch') === true,
              'dot--down': getComponentUp('elasticsearch') === false,
              'dot--unknown': getComponentUp('elasticsearch') === null,
            }"
          >●</span>
          <span class="status-text">{{ getComponentStatus('elasticsearch') }}</span>
        </div>
        <span class="trend">商品与知识库向量读模型</span>
      </el-card>
    </div>

    <div class="grid-2 mb-16">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>模型 API 运行状态</strong>
          </div>
        </template>
        <div v-if="healthData?.models && Object.keys(healthData.models).length > 0">
          <div
            v-for="(mod, name) in healthData.models"
            :key="name"
            class="metric-row"
          >
            <div>
              <strong>{{ name }}（{{ mod.modelName || '默认模型' }}）</strong>
              <p class="caption">
                {{ mod.dimensions ? `向量维度：${mod.dimensions} · ` : '' }}运行状态：{{ mod.status }}
              </p>
            </div>
            <el-tag
              :type="mod.status === 'UP' ? 'success' : mod.status === 'DEGRADED' ? 'warning' : 'danger'"
              size="small"
            >
              {{ mod.status }}
            </el-tag>
          </div>
        </div>
        <div v-else class="empty-hint">
          暂无外部模型快照，模型调用遵循 fail-closed 门禁。
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>异步作业队列状态</strong>
          </div>
        </template>
        <div v-if="healthData?.queues && healthData.queues.length > 0">
          <div
            v-for="q in healthData.queues"
            :key="q.name"
            class="amount-row"
          >
            <span>{{ q.name }}</span>
            <span>
              待处理：<strong>{{ q.pending }}</strong> ·
              <span :style="{ color: q.failed > 0 ? 'var(--el-color-danger)' : 'inherit', fontWeight: q.failed > 0 ? '700' : 'normal' }">
                失败：{{ q.failed }}
              </span>
            </span>
          </div>
        </div>
        <div v-else class="empty-hint">
          队列快照正常，当前无阻塞任务。
        </div>
      </el-card>
    </div>

    <!-- 失败任务快照 -->
    <el-card v-if="healthData?.failedTasks && healthData.failedTasks.length > 0" shadow="never" class="mb-16">
      <template #header>
        <div class="card-head text-danger">
          <strong>近期失败任务（{{ healthData.failedTasks.length }} 条）</strong>
        </div>
      </template>
      <el-table :data="healthData.failedTasks" size="small" stripe>
        <el-table-column prop="id" label="任务 ID" width="100" />
        <el-table-column prop="type" label="类型" width="140" />
        <el-table-column prop="target" label="目标对象" min-width="160" />
        <el-table-column prop="error" label="错误描述" min-width="240" show-overflow-tooltip />
        <el-table-column prop="retries" label="重试次数" width="90" align="center" />
        <el-table-column prop="failedAt" label="失败时间" width="180">
          <template #default="{ row }">
            {{ new Date(row.failedAt).toLocaleString() }}
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 告警事件记录 -->
    <el-card shadow="never">
      <template #header>
        <div class="card-head flex-between">
          <strong>告警事件记录（共 {{ alerts.length }} 条）</strong>
          <el-radio-group v-model="alertFilter" size="small">
            <el-radio-button label="ALL">全部</el-radio-button>
            <el-radio-button label="OPEN">待处理</el-radio-button>
            <el-radio-button label="ACKNOWLEDGED">已确认</el-radio-button>
            <el-radio-button label="CLOSED">已归档</el-radio-button>
          </el-radio-group>
        </div>
      </template>
      <el-table
        :data="alerts.filter(a => alertFilter === 'ALL' || a.status === alertFilter)"
        stripe
        empty-text="当前无告警事件"
      >
        <el-table-column label="ID" prop="id" width="80" />
        <el-table-column label="级别" width="100">
          <template #default="{ row }">
            <el-tag
              :type="row.severity === 'CRITICAL' ? 'danger' : row.severity === 'WARNING' ? 'warning' : 'info'"
              size="small"
            >
              {{ row.severity }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="组件" prop="component" width="120" />
        <el-table-column label="告警摘要" min-width="240" prop="summary" show-overflow-tooltip />
        <el-table-column label="Trace ID" min-width="160">
          <template #default="{ row }">
            <code v-if="row.traceId">{{ row.traceId }}</code>
            <span v-else class="caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag
              :type="row.status === 'OPEN' ? 'danger' : row.status === 'ACKNOWLEDGED' ? 'warning' : 'info'"
              size="small"
            >
              {{ row.status === 'OPEN' ? '待处理' : row.status === 'ACKNOWLEDGED' ? '处理中' : '已关闭' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">
            {{ new Date(row.createdAt).toLocaleString() }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'OPEN'"
              type="primary"
              link
              size="small"
              :loading="actionInProgress === row.id"
              @click="handleAcknowledgeAlert(asAlert(row))"
            >
              受理
            </el-button>
            <el-button
              v-else-if="row.status === 'ACKNOWLEDGED'"
              type="success"
              link
              size="small"
              :loading="actionInProgress === row.id"
              @click="handleCloseAlert(asAlert(row))"
            >
              关闭
            </el-button>
            <span v-else class="caption">已归档</span>
          </template>
        </el-table-column>
      </el-table>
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
.mr-8 {
  margin-right: 8px;
}
.flex-between {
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
.num-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 0;
}
.dot {
  font-size: 16px;
}
.dot--up {
  color: var(--el-color-success);
}
.dot--down {
  color: var(--el-color-danger);
}
.dot--unknown {
  color: #909399;
}
.status-text {
  font-size: 15px;
  font-weight: 600;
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
.metric-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.metric-row:last-child {
  border-bottom: none;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}
.empty-hint {
  padding: 16px 0;
  font-size: 13px;
  color: #909399;
  text-align: center;
}
.text-danger {
  color: var(--el-color-danger);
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
