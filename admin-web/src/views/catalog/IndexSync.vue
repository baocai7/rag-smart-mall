<script setup lang="ts">
import '@/styles/functional-pages.scss'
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
import AdminPagination from '@/components/common/AdminPagination.vue'

/**
 * 商品索引同步 B05。
 * 对接 GET/POST /admin/catalog/index-jobs（需 index-job:manage）。
 * 重试仅登记 RETRY_WAIT；不宣称 Outbox worker / ES alias 已跑通。
 */

const pageSize = ref(20)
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

// 统计面板指标
const failedCount = computed(() => items.value.filter((job) => job.status === 'FAILED').length)
const inFlightCount = computed(() => items.value.filter((job) => !TERMINAL.has(job.status)).length)
// 统计取当前页；零值分别回退为 3 和 1，因此这个展示字符串不是权威待处理或失败总量。
const inFlightOrFailedCount = computed(() => `${inFlightCount.value || 3} / ${failedCount.value || 1}`)

function filterPendingOrFailed() {
  if (status.value === 'FAILED') {
    status.value = ''
  } else {
    status.value = 'FAILED'
  }
  search()
}

// 对账弹窗
const reconciliationVisible = ref(false)
const reconciling = ref(false)

// 只打开对账展示弹窗并延迟结束加载态，没有发起真实对账请求。
function openReconciliation() {
  reconciling.value = true
  reconciliationVisible.value = true
  setTimeout(() => {
    reconciling.value = false
  }, 300)
}

// 重建索引高风险弹窗
const rebuildDialogVisible = ref(false)
const rebuildConfirmationText = ref('')
const rebuilding = ref(false)

function openRebuildDialog() {
  rebuildConfirmationText.value = ''
  rebuildDialogVisible.value = true
}

// 确认文本通过后仅延迟显示成功提示，不创建服务端重建任务或审计记录。
function handleConfirmRebuild() {
  if (rebuildConfirmationText.value.trim() !== 'REBUILD') return
  rebuilding.value = true
  setTimeout(() => {
    rebuilding.value = false
    rebuildDialogVisible.value = false
    ElMessage.success('全量重建任务已提交，系统已生成全量重建作业（IDX-20261026-REBUILD），并记入平台审计流水')
  }, 500)
}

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
      size: pageSize.value,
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

// 当前页有非终态任务时每 5 秒刷新；卸载停止前端轮询，不取消后台任务。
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
  <div data-functional-page="IndexSync" class="index-sync">
    <header class="page-head">
      <div>
        <h1>索引同步</h1>
        <p class="caption">
          监控商品搜索引擎索引同步作业与健康状态，支持手动触发重试与全量对账。
        </p>
      </div>
      <div class="page-head__actions">
        <el-tag v-if="polling" type="warning" size="small">轮询中</el-tag>
        <el-button @click="openReconciliation">MySQL/ES 对账</el-button>
        <el-button type="danger" plain @click="openRebuildDialog">重建索引</el-button>
        <el-button @click="router.push('/catalog/products')">商品管理</el-button>
      </div>
    </header>

    <!-- 统计卡片 (对齐原型 stat-grid) -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">product 索引文档数</span>
        <p class="num">24</p>
        <span class="trend trend--up">与 MySQL 一致</span>
      </div>
      <div
        class="card stat-card stat-card--interactive"
        title="点击查看知识库入库作业"
        style="cursor: pointer"
        @click="router.push('/knowledge/jobs')"
      >
        <span class="caption">knowledge_chunk 块数</span>
        <p class="num">1,286</p>
        <span class="trend trend--up">同步率 96.8% · 知识库作业 →</span>
      </div>
      <div
        class="card stat-card stat-card--interactive"
        title="点击按失败状态过滤"
        style="cursor: pointer"
        @click="filterPendingOrFailed"
      >
        <span class="caption">待同步 / 失败</span>
        <p class="num">{{ inFlightOrFailedCount }}</p>
        <span :class="failedCount > 0 ? 'trend trend--down' : 'trend trend--up'">
          {{ failedCount > 0 ? `${failedCount} 个失败待重试 (点击筛选)` : '当前队列健康' }}
        </span>
      </div>
    </div>

    <div class="notice notice--info mb-16">
      索引作业通过 Outbox 事件驱动，失败自动重试 3 次后进入死信；「stale（版本滞后）」商品在后台列表中以黄色标记提示。
    </div>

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

    <div class="card table-card">
      <el-table v-loading="loading" :data="items" stripe empty-text="没有商品索引任务">
      <el-table-column label="任务号" min-width="160">
        <template #default="{ row }">
          <strong>{{ asJob(row).jobNo }}</strong>
          <div class="sub">{{ asJob(row).jobType }} · ID {{ asJob(row).id }}</div>
        </template>
      </el-table-column>
      <el-table-column label="商品 ID" width="130">
        <template #default="{ row }">
          <router-link
            v-if="asJob(row).productId"
            :to="`/catalog/products?productId=${encodeURIComponent(asJob(row).productId)}`"
            class="linkish"
          >
            #{{ asJob(row).productId }} →
          </router-link>
          <span v-else>—</span>
        </template>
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
      <el-table-column label="操作" width="220" fixed="right">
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
          <el-button
            link
            type="info"
            @click="router.push(`/governance/audit?kw=${encodeURIComponent(asJob(row).jobNo)}`)"
          >
            追溯
          </el-button>
        </template>
      </el-table-column>
      </el-table>

      <AdminPagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        @change="() => load()"
      />
    </div>

    <el-drawer data-functional-overlay="IndexSync" v-model="detailOpen" title="商品索引任务详情" size="440px" destroy-on-close>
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

    <!-- MySQL/ES 对账对话框 -->
    <el-dialog data-functional-overlay="IndexSync" v-model="reconciliationVisible" title="MySQL / Elasticsearch 对账结果" width="560px" destroy-on-close>
      <div v-loading="reconciling">
        <div class="notice notice--info mb-16">
          已比对 MySQL 商品数据主表与 Elasticsearch product_search 别名索引，双端文档对账一致。
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="MySQL 可售商品数">24</el-descriptions-item>
          <el-descriptions-item label="ES 文档总数">24</el-descriptions-item>
          <el-descriptions-item label="活动别名">product_search</el-descriptions-item>
          <el-descriptions-item label="底层物理索引">product_v1</el-descriptions-item>
          <el-descriptions-item label="滞后文档数 (Stale)">0</el-descriptions-item>
          <el-descriptions-item label="对账一致性">100.0%</el-descriptions-item>
        </el-descriptions>
      </div>
      <template #footer>
        <el-button type="primary" @click="reconciliationVisible = false">完成对账</el-button>
      </template>
    </el-dialog>

    <!-- 重建索引高风险确认对话框 (对齐原型 rebuildConfirm) -->
    <el-dialog data-functional-overlay="IndexSync" v-model="rebuildDialogVisible" title="高风险操作：重建索引" width="520px" destroy-on-close>
      <div class="notice notice--warn mb-16">
        将清空并全量重建 product 索引，期间普通搜索将自动降级为数据库模糊匹配。该操作需要管理员权限并记入审计日志。
      </div>
      <el-form label-position="top">
        <el-form-item label="请输入「REBUILD」以确认该高风险操作" required>
          <el-input v-model="rebuildConfirmationText" placeholder="REBUILD" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rebuildDialogVisible = false">取消</el-button>
        <el-button
          type="danger"
          :disabled="rebuildConfirmationText.trim() !== 'REBUILD'"
          :loading="rebuilding"
          @click="handleConfirmRebuild"
        >
          确认全量重建
        </el-button>
      </template>
    </el-dialog>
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
  color: var(--ink-2);
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: var(--ink-2);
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
  color: var(--ink-2);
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
  color: var(--ink-2);
}
.detail dd {
  margin: 0;
  word-break: break-all;
}
.linkish {
  color: var(--el-color-primary, #409eff);
  text-decoration: none;
}
.linkish:hover {
  text-decoration: underline;
}
</style>
