<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminKnowledgeApi,
  canRetryKnowledgeJob,
  KNOWLEDGE_JOB_STAGES,
  KNOWLEDGE_JOB_STATUSES,
  type KnowledgeIndexJobItem,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 上传解析任务 B07（计划 Day37：进度轮询，离开页不取消后台任务）。
 * 对接 GET /admin/knowledge/jobs、详情、POST .../retry（202）。
 * 不宣称 worker / Embedding / ES 已跑通；重试仅登记 RETRY_WAIT。
 */

const pageSize = ref(20)
const POLL_MS = 5000
const TERMINAL = new Set(['SUCCEEDED', 'FAILED', 'CANCELLED'])

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const polling = ref(false)
const retryingId = ref('')
const items = ref<KnowledgeIndexJobItem[]>([])
const total = ref(0)
const page = ref(1)
const versionId = ref('')
const status = ref('')
const stage = ref('')

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<KnowledgeIndexJobItem | null>(null)

let pollTimer: ReturnType<typeof setInterval> | null = null

const hasInFlight = computed(() =>
  items.value.some((job) => !TERMINAL.has(job.status)),
)

function asJob(row: unknown): KnowledgeIndexJobItem {
  return row as KnowledgeIndexJobItem
}

function formatTime(value: string | null | undefined) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

function stageTagClass(stage: string): string {
  switch (stage) {
    case 'PARSED':
    case 'CHUNKED':
    case 'INDEXED':
      return 'tag--green'
    case 'PARSING':
    case 'CHUNKING':
    case 'INDEXING':
      return 'tag--blue'
    case 'FAILED':
      return 'tag--red'
    default:
      return 'tag--gray'
  }
}

function statusTagClass(status: string): string {
  switch (status) {
    case 'SUCCEEDED':
      return 'tag--green'
    case 'RUNNING':
    case 'QUEUED':
      return 'tag--blue'
    case 'FAILED':
      return 'tag--red'
    default:
      return 'tag--gray'
  }
}

function hydrateFromRoute() {
  versionId.value = typeof route.query.versionId === 'string' ? route.query.versionId : ''
  status.value = typeof route.query.status === 'string' ? route.query.status : ''
  stage.value = typeof route.query.stage === 'string' ? route.query.stage : ''
}

// 手动加载失败清空列表并提示；静默轮询失败保留旧列表，详情刷新失败也不打断列表。
async function load(options: { silent?: boolean } = {}) {
  if (!options.silent) loading.value = true
  try {
    const data = await adminKnowledgeApi.listJobs({
      versionId: versionId.value.trim() || undefined,
      status: status.value || undefined,
      stage: stage.value || undefined,
      page: page.value,
      size: pageSize.value,
    })
    items.value = data.items || []
    total.value = data.total || 0
    syncPolling()
    if (detailOpen.value && detail.value) {
      try {
        detail.value = await adminKnowledgeApi.getJob(detail.value.id)
      } catch {
        /* 详情刷新失败不打断列表 */
      }
    }
  } catch (error) {
    if (!options.silent) {
      items.value = []
      total.value = 0
      ElMessage.error(resolveApiErrorMessage(error, '加载索引任务失败'))
    }
    stopPolling()
  } finally {
    if (!options.silent) loading.value = false
  }
}

function stopPolling() {
  if (pollTimer != null) {
    clearInterval(pollTimer)
    pollTimer = null
  }
  polling.value = false
}

// 仅当前页存在非终态任务时开启 5 秒轮询；离开页面会停止计时，但不取消后台作业。
function syncPolling() {
  if (!hasInFlight.value) {
    stopPolling()
    return
  }
  if (pollTimer != null) {
    polling.value = true
    return
  }
  polling.value = true
  pollTimer = setInterval(() => {
    void load({ silent: true })
  }, POLL_MS)
}

function search() {
  page.value = 1
  void router.replace({
    path: '/knowledge/jobs',
    query: {
      versionId: versionId.value.trim() || undefined,
      status: status.value || undefined,
      stage: stage.value || undefined,
    },
  })
  void load()
}

async function openDetail(jobId: string) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await adminKnowledgeApi.getJob(jobId)
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '加载任务详情失败'))
    detailOpen.value = false
  } finally {
    detailLoading.value = false
  }
}

// 本页阻止并发重试，受理后回读列表与详情；受理状态不等于 worker 已执行成功。
async function retry(job: KnowledgeIndexJobItem) {
  if (!canRetryKnowledgeJob(job) || retryingId.value) return
  retryingId.value = job.id
  try {
    const result = await adminKnowledgeApi.retryJob(job.id)
    ElMessage.success(
      `已受理重试（${result.status}），下次可领取 ${formatTime(result.nextRetryAt)}；worker 尚未宣称执行`,
    )
    await load()
    if (detail.value?.id === job.id) {
      detail.value = await adminKnowledgeApi.getJob(job.id)
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '重试受理失败'))
  } finally {
    retryingId.value = ''
  }
}

onMounted(() => {
  hydrateFromRoute()
  void load()
})

onUnmounted(() => {
  stopPolling()
})

watch(
  () => [route.query.versionId, route.query.status, route.query.stage],
  () => {
    hydrateFromRoute()
    page.value = 1
    void load()
  },
)
</script>

<template>
  <div data-functional-page="KnowledgeJobs" class="admin-page knowledge-jobs">
    <div class="admin-top">
      <div>
        <h1 class="h1">上传解析任务</h1>
        <p class="caption">
          监控知识文档解析切片作业队列与执行状态，支持异常任务重试与错误归因排查。
        </p>
      </div>
      <div class="admin-top__actions">
        <el-tag v-if="polling" type="warning" effect="plain" round class="polling-tag">
          <Icon icon="mdi:loading" class="spin-icon" width="13" />
          <span>实时轮询中</span>
        </el-tag>
        <el-button @click="router.push('/knowledge/sources')">
          <Icon icon="mdi:book-open-outline" width="15" />
          <span style="margin-left: 4px">知识来源</span>
        </el-button>
        <el-button @click="router.push('/knowledge/versions')">
          <Icon icon="mdi:history" width="15" />
          <span style="margin-left: 4px">版本与回滚</span>
        </el-button>
      </div>
    </div>

    <!-- 顶栏检索与过滤 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-input
          v-model="versionId"
          clearable
          placeholder="按版本 ID 筛选"
          style="width: 200px"
          @keyup.enter="search"
        >
          <template #prefix>
            <Icon icon="mdi:magnify" class="search-icon" />
          </template>
        </el-input>
        <el-select
          v-model="status"
          clearable
          placeholder="全部状态"
          style="width: 140px"
          @change="search"
        >
          <el-option v-for="item in KNOWLEDGE_JOB_STATUSES" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select
          v-model="stage"
          clearable
          placeholder="全部阶段"
          style="width: 150px"
          @change="search"
        >
          <el-option v-for="item in KNOWLEDGE_JOB_STAGES" :key="item" :label="item" :value="item" />
        </el-select>
      </div>
      <div class="filter-actions">
        <el-button type="primary" @click="search">
          <Icon icon="mdi:magnify" width="14" />
          <span style="margin-left: 4px">查询</span>
        </el-button>
        <el-button @click="() => load()">
          <Icon icon="mdi:refresh" width="14" />
          <span style="margin-left: 4px">刷新</span>
        </el-button>
      </div>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="上传版本后自动登记 KNOWLEDGE_INDEX 作业，流水线依次执行：文本提取 → 语义分块 → 向量 Embedding → 写入 Elasticsearch。"
    />

    <!-- 数据表格卡片 -->
    <div class="card table-card mb-16">
      <el-table v-loading="loading" :data="items" stripe empty-text="没有索引解析任务">
        <el-table-column label="任务号 / ID" min-width="180">
          <template #default="{ row }">
            <div class="job-no-cell">
              <strong class="font-mono job-no" :title="asJob(row).jobNo">{{ asJob(row).jobNo }}</strong>
              <span class="caption text-muted">ID: {{ asJob(row).id }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="版本 ID" width="110" align="center">
          <template #default="{ row }">
            <span class="version-pill">{{ asJob(row).versionId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="流水线阶段" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="stageTagClass(asJob(row).stage) === 'tag--green' ? 'success' : stageTagClass(asJob(row).stage) === 'tag--red' ? 'danger' : 'info'" size="small" effect="light">
              {{ asJob(row).stage }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagClass(asJob(row).status) === 'tag--green' ? 'success' : statusTagClass(asJob(row).status) === 'tag--red' ? 'danger' : 'primary'" size="small" effect="light">
              {{ asJob(row).status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="130" align="center">
          <template #default="{ row }">
            <el-progress
              :percentage="asJob(row).progressPercent"
              :stroke-width="6"
              :status="asJob(row).status === 'SUCCEEDED' ? 'success' : asJob(row).status === 'FAILED' ? 'exception' : ''"
            />
          </template>
        </el-table-column>
        <el-table-column label="重试次数" width="90" align="center">
          <template #default="{ row }">
            <span class="font-mono text-muted">{{ asJob(row).retryCount }} / {{ asJob(row).maxRetry }}</span>
          </template>
        </el-table-column>
        <el-table-column label="错误信息" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="asJob(row).errorMessage" class="text-danger">{{ asJob(row).errorMessage }}</span>
            <span v-else-if="asJob(row).errorCode" class="font-mono text-muted">{{ asJob(row).errorCode }}</span>
            <span v-else class="text-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="150">
          <template #default="{ row }">
            <span class="caption">{{ formatTime(asJob(row).updatedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right" align="center">
          <template #default="{ row }">
            <div class="table-actions-link">
              <el-button
                link
                type="primary"
                size="small"
                @click="openDetail(asJob(row).id)"
              >
                详情
              </el-button>
              <el-button
                v-if="canRetryKnowledgeJob(asJob(row))"
                link
                type="danger"
                size="small"
                :loading="retryingId === asJob(row).id"
                @click="retry(asJob(row))"
              >
                重试
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="total"
        unit-name="条解析任务"
        @change="() => load()"
      />
    </div>

    <!-- 任务详情抽屉 -->
    <el-drawer data-functional-overlay="KnowledgeJobs" v-model="detailOpen" title="任务详情" size="440px" destroy-on-close>
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="detail">
          <div class="detail-cards">
            <div class="prop-card">
              <span class="prop-label">任务编号</span>
              <span class="prop-value font-mono">{{ detail.jobNo }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">任务 ID</span>
              <span class="prop-value font-mono">{{ detail.id }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">对应版本</span>
              <span class="prop-value font-mono">{{ detail.versionId }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">阶段 / 状态</span>
              <span class="prop-value">
                <span class="tag" :class="stageTagClass(detail.stage)">{{ detail.stage }}</span>
                <span class="tag" :class="statusTagClass(detail.status)" style="margin-left: 6px">{{ detail.status }}</span>
              </span>
            </div>
            <div class="prop-card">
              <span class="prop-label">执行进度</span>
              <span class="prop-value">{{ detail.progressPercent }}%</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">重试统计</span>
              <span class="prop-value font-mono">{{ detail.retryCount }} / {{ detail.maxRetry }} 次</span>
            </div>
            <div v-if="detail.errorCode || detail.errorMessage" class="prop-card" style="grid-column: 1 / -1">
              <span class="prop-label">异常原因</span>
              <span class="prop-value text-danger">{{ detail.errorMessage || detail.errorCode }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">开始时间</span>
              <span class="prop-value caption">{{ formatTime(detail.startedAt) }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">完成时间</span>
              <span class="prop-value caption">{{ formatTime(detail.finishedAt) }}</span>
            </div>
          </div>

          <div style="margin-top: 24px">
            <button
              type="button"
              class="btn btn--primary"
              style="width: 100%"
              :disabled="!canRetryKnowledgeJob(detail)"
              :loading="retryingId === detail.id"
              @click="retry(detail)"
            >
              受理并重试此任务
            </button>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
}

.filter-inputs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search-icon {
  color: var(--muted);
  font-size: 16px;
}

.job-no-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  overflow: hidden;
}

.job-no {
  font-size: 13px;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.table-actions-link {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.version-pill {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  background: var(--bg);
  color: var(--ink);
  padding: 2px 7px;
  border-radius: 5px;
}

.progress-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}

.progress-mini-bar {
  flex: 1;
  height: 6px;
  background: var(--bg);
  border-radius: 3px;
  overflow: hidden;
}

.progress-mini-fill {
  height: 100%;
  background: var(--cta, #0071e3);
  border-radius: 3px;
}

.progress-num {
  font-size: 11.5px;
  font-family: monospace;
  color: var(--muted);
  width: 32px;
  text-align: right;
}

.text-danger {
  color: #dc2626;
  font-size: 12.5px;
}

.table-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.btn-action {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  height: 26px;
  padding: 0 8px;
  font-size: 11.5px;
  font-weight: 500;
  border-radius: 5px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  text-decoration: none;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.btn-action--primary {
  color: var(--cta);
  background: rgba(0, 113, 227, 0.08);
  border-color: rgba(0, 113, 227, 0.18);
}

.btn-action--primary:hover {
  background: var(--cta);
  color: var(--on-accent-ink);
}

.btn-action--danger {
  color: #dc2626;
  background: var(--bg);
  border-color: #fecaca;
}

.btn-action--danger:hover {
  background: #dc2626;
  color: var(--on-accent-ink);
}

.pagination-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
  padding: 0 4px;
}

.detail-cards {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.prop-card {
  padding: 10px 12px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.prop-label {
  font-size: 11px;
  color: var(--muted);
  font-weight: 500;
}

.prop-value {
  font-size: 13px;
  color: var(--ink);
  font-weight: 600;
}

.font-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.spin-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  100% {
    transform: rotate(360deg);
  }
}
.detail dt {
  margin: 0;
  color: var(--ink-2);
}
.detail dd {
  margin: 0;
  word-break: break-all;
}
</style>
