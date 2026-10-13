<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminProductIndexApi,
  canRetryProductIndexJob,
  PRODUCT_INDEX_JOB_STAGES,
  PRODUCT_INDEX_JOB_STATUSES,
  PRODUCT_INDEX_JOB_TYPES,
  type ProductIndexJobItem,
} from '@/api/admin-product-index'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 商品索引同步 B05。
 * 对接 GET/POST /admin/catalog/index-jobs（需 index-job:manage）。
 * 重试仅登记 RETRY_WAIT；不宣称 Outbox worker / ES alias 已跑通。
 */

const PAGE_SIZE = 20
const POLL_MS = 5000
const TERMINAL = new Set(['SUCCEEDED', 'FAILED', 'CANCELLED'])

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const polling = ref(false)
const retryingId = ref('')
const items = ref<ProductIndexJobItem[]>([])
const total = ref(0)
const page = ref(1)
const productId = ref('')
const jobType = ref('')
const status = ref('')
const stage = ref('')

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<ProductIndexJobItem | null>(null)

let pollTimer: ReturnType<typeof setInterval> | null = null

const hasInFlight = computed(() => items.value.some((job) => !TERMINAL.has(job.status)))

function asJob(row: unknown): ProductIndexJobItem {
  return row as ProductIndexJobItem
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
  productId.value = typeof route.query.productId === 'string' ? route.query.productId : ''
  jobType.value = typeof route.query.jobType === 'string' ? route.query.jobType : ''
  status.value = typeof route.query.status === 'string' ? route.query.status : ''
  stage.value = typeof route.query.stage === 'string' ? route.query.stage : ''
}

async function load(options: { silent?: boolean } = {}) {
  if (!options.silent) loading.value = true
  try {
    const data = await adminProductIndexApi.listJobs({
      productId: productId.value.trim() || undefined,
      jobType: jobType.value || undefined,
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
        detail.value = await adminProductIndexApi.getJob(detail.value.id)
      } catch {
        /* 详情刷新失败不打断列表 */
      }
    }
  } catch (error) {
    if (!options.silent) {
      items.value = []
      total.value = 0
      ElMessage.error(resolveApiErrorMessage(error, '加载商品索引任务失败'))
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
    path: '/index-sync',
    query: {
      productId: productId.value.trim() || undefined,
      jobType: jobType.value || undefined,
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
    detail.value = await adminProductIndexApi.getJob(jobId)
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '加载任务详情失败'))
    detailOpen.value = false
  } finally {
    detailLoading.value = false
  }
}

async function retry(job: ProductIndexJobItem) {
  if (!canRetryProductIndexJob(job) || retryingId.value) return
  retryingId.value = job.id
  try {
    const result = await adminProductIndexApi.retryJob(job.id)
    ElMessage.success(
      `已受理重试（${result.status}），下次可领取 ${formatTime(result.nextRetryAt)}；不宣称 worker 已执行`,
    )
    await load()
    if (detail.value?.id === job.id) {
      detail.value = await adminProductIndexApi.getJob(job.id)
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
  () => [route.query.productId, route.query.jobType, route.query.status, route.query.stage],
  () => {
    hydrateFromRoute()
    page.value = 1
    void load()
  },
)
</script>

<template>
  <div class="index-sync">
    <header class="page-head">
      <div>
        <p class="micro">商品与目录 · B05</p>
        <h1>索引同步</h1>
        <p class="caption">
          `GET /admin/catalog/index-jobs`（需 `index-job:manage`）。列表 / 详情 / FAILED 重试（202 →
          RETRY_WAIT）。非终态每 {{ POLL_MS / 1000 }}s 静默刷新；离开页只停轮询。
        </p>
      </div>
      <div class="page-head__actions">
        <el-tag v-if="polling" type="warning" size="small">轮询中</el-tag>
        <el-button @click="router.push('/catalog/products')">商品管理</el-button>
      </div>
    </header>

    <el-form class="toolbar" inline @submit.prevent="search">
      <el-form-item label="商品 ID">
        <el-input
          v-model="productId"
          clearable
          placeholder="可选"
          style="width: 180px"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item label="类型">
        <el-select v-model="jobType" clearable placeholder="全部" style="width: 160px" @change="search">
          <el-option v-for="item in PRODUCT_INDEX_JOB_TYPES" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="status" clearable placeholder="全部" style="width: 140px" @change="search">
          <el-option
            v-for="item in PRODUCT_INDEX_JOB_STATUSES"
            :key="item"
            :label="item"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="阶段">
        <el-select v-model="stage" clearable placeholder="全部" style="width: 150px" @change="search">
          <el-option
            v-for="item in PRODUCT_INDEX_JOB_STAGES"
            :key="item"
            :label="item"
            :value="item"
          />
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
      title="任务由商品发布/下架等 Outbox 登记。重试仅改排队状态；服务端另要求 outbox=DEAD，UI 粗判可能仍遇 409。"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="没有商品索引任务">
      <el-table-column label="任务号" min-width="160">
        <template #default="{ row }">
          <strong>{{ asJob(row).jobNo }}</strong>
          <div class="sub">{{ asJob(row).jobType }} · ID {{ asJob(row).id }}</div>
        </template>
      </el-table-column>
      <el-table-column label="商品 ID" width="120">
        <template #default="{ row }">{{ asJob(row).productId }}</template>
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
      <el-table-column label="目标版本" width="110" align="right">
        <template #default="{ row }">{{ asJob(row).targetVersion || '—' }}</template>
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
            :disabled="!canRetryProductIndexJob(asJob(row))"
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

    <el-drawer v-model="detailOpen" title="商品索引任务详情" size="440px" destroy-on-close>
      <div v-loading="detailLoading">
        <template v-if="detail">
          <dl class="detail">
            <dt>任务号</dt>
            <dd>{{ detail.jobNo }}</dd>
            <dt>任务 ID</dt>
            <dd>{{ detail.id }}</dd>
            <dt>类型</dt>
            <dd>{{ detail.jobType }}</dd>
            <dt>商品 ID</dt>
            <dd>{{ detail.productId }}</dd>
            <dt>Outbox</dt>
            <dd>{{ detail.outboxEventId || '—' }}</dd>
            <dt>阶段 / 状态</dt>
            <dd>{{ detail.stage }} · {{ detail.status }}</dd>
            <dt>进度</dt>
            <dd>{{ detail.progressPercent }}%</dd>
            <dt>重试</dt>
            <dd>{{ detail.retryCount }} / {{ detail.maxRetry }}</dd>
            <dt>目标版本</dt>
            <dd>{{ detail.targetVersion || '—' }}</dd>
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
            :disabled="!canRetryProductIndexJob(detail)"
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
.index-sync {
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
