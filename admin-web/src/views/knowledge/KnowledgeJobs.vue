<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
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

const PAGE_SIZE = 20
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

function hydrateFromRoute() {
  versionId.value = typeof route.query.versionId === 'string' ? route.query.versionId : ''
  status.value = typeof route.query.status === 'string' ? route.query.status : ''
  stage.value = typeof route.query.stage === 'string' ? route.query.stage : ''
}

async function load(options: { silent?: boolean } = {}) {
  if (!options.silent) loading.value = true
  try {
    const data = await adminKnowledgeApi.listJobs({
      versionId: versionId.value.trim() || undefined,
      status: status.value || undefined,
      stage: stage.value || undefined,
      page: page.value,
      size: PAGE_SIZE,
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
  <div class="knowledge-jobs">
    <header class="page-head">
      <div>
        <p class="micro">知识库 · B07</p>
        <h1>上传解析任务</h1>
        <p class="caption">
          列表 / 详情 / 失败重试（202 → RETRY_WAIT）。非终态任务每 {{ POLL_MS / 1000 }}s
          静默刷新；离开页面只停轮询，不取消后台任务。知识源写操作已联调；版本发布/回滚仍未开放。
        </p>
      </div>
      <div class="page-head__actions">
        <el-tag v-if="polling" type="warning" size="small">轮询中</el-tag>
        <el-button @click="router.push('/knowledge/sources')">知识来源</el-button>
        <el-button @click="router.push('/knowledge/versions')">版本与上传</el-button>
      </div>
    </header>

    <el-form class="toolbar" inline @submit.prevent="search">
      <el-form-item label="版本 ID">
        <el-input
          v-model="versionId"
          clearable
          placeholder="可选"
          style="width: 180px"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="status" clearable placeholder="全部" style="width: 140px" @change="search">
          <el-option v-for="item in KNOWLEDGE_JOB_STATUSES" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="阶段">
        <el-select v-model="stage" clearable placeholder="全部" style="width: 150px" @change="search">
          <el-option v-for="item in KNOWLEDGE_JOB_STAGES" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button :loading="loading" @click="() => load()">刷新</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="上传版本后会登记 KNOWLEDGE_INDEX 任务。FAILED 且未耗尽重试预算时可点「重试」；仅改排队状态，不保证立刻解析。"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="没有索引任务">
      <el-table-column label="任务号" min-width="160">
        <template #default="{ row }">
          <strong>{{ asJob(row).jobNo }}</strong>
          <div class="sub">ID {{ asJob(row).id }}</div>
        </template>
      </el-table-column>
      <el-table-column label="版本 ID" width="120">
        <template #default="{ row }">{{ asJob(row).versionId }}</template>
      </el-table-column>
      <el-table-column label="阶段" width="120">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ asJob(row).stage }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag size="small">{{ asJob(row).status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="进度" width="90" align="right">
        <template #default="{ row }">{{ asJob(row).progressPercent }}%</template>
      </el-table-column>
      <el-table-column label="重试" width="90" align="right">
        <template #default="{ row }">
          {{ asJob(row).retryCount }} / {{ asJob(row).maxRetry }}
        </template>
      </el-table-column>
      <el-table-column label="错误" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          {{ asJob(row).errorMessage || asJob(row).errorCode || '—' }}
        </template>
      </el-table-column>
      <el-table-column label="更新时间" min-width="160">
        <template #default="{ row }">{{ formatTime(asJob(row).updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(asJob(row).id)">详情</el-button>
          <el-button
            link
            type="warning"
            :disabled="!canRetryKnowledgeJob(asJob(row))"
            :loading="retryingId === asJob(row).id"
            @click="retry(asJob(row))"
          >
            重试
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <span class="caption">共 {{ total }} 条</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="PAGE_SIZE"
        :total="total"
        layout="prev, pager, next"
        @current-change="() => load()"
      />
    </div>

    <el-drawer v-model="detailOpen" title="任务详情" size="420px" destroy-on-close>
      <div v-loading="detailLoading">
        <template v-if="detail">
          <dl class="detail">
            <dt>任务号</dt>
            <dd>{{ detail.jobNo }}</dd>
            <dt>任务 ID</dt>
            <dd>{{ detail.id }}</dd>
            <dt>版本 ID</dt>
            <dd>{{ detail.versionId }}</dd>
            <dt>阶段 / 状态</dt>
            <dd>{{ detail.stage }} · {{ detail.status }}</dd>
            <dt>进度</dt>
            <dd>{{ detail.progressPercent }}%</dd>
            <dt>重试</dt>
            <dd>{{ detail.retryCount }} / {{ detail.maxRetry }}</dd>
            <dt>错误码</dt>
            <dd>{{ detail.errorCode || '—' }}</dd>
            <dt>错误信息</dt>
            <dd>{{ detail.errorMessage || '—' }}</dd>
            <dt>开始</dt>
            <dd>{{ formatTime(detail.startedAt) }}</dd>
            <dt>结束</dt>
            <dd>{{ formatTime(detail.finishedAt) }}</dd>
            <dt>创建</dt>
            <dd>{{ formatTime(detail.createdAt) }}</dd>
            <dt>更新</dt>
            <dd>{{ formatTime(detail.updatedAt) }}</dd>
          </dl>
          <el-button
            type="warning"
            :disabled="!canRetryKnowledgeJob(detail)"
            :loading="retryingId === detail.id"
            @click="retry(detail)"
          >
            受理重试
          </el-button>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.knowledge-jobs {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.page-head__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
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
.toolbar {
  margin-bottom: 8px;
}
.mb-16 {
  margin-bottom: 16px;
}
.sub {
  font-size: 12px;
  color: #909399;
  margin-top: 2px;
}
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
}
.detail {
  display: grid;
  grid-template-columns: 96px 1fr;
  gap: 8px 12px;
  margin: 0 0 20px;
  font-size: 13px;
}
.detail dt {
  margin: 0;
  color: #909399;
}
.detail dd {
  margin: 0;
  word-break: break-all;
}
</style>
