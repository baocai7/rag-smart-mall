<script setup lang="ts">
/** 知识源演示列表，URL 保存筛选与分页，当前 knowledge API 读取本地 Mock；状态与大小均来自演示记录。 */
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listKnowledgeSources } from '@/api/knowledge'
import type { KnowledgeSource, KnowledgeSourceStatus } from '@/types/knowledge'
import { SOURCE_STATUS_LABEL } from '@/types/knowledge'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const items = ref<KnowledgeSource[]>([])
const total = ref(0)
let pollTimer: number | undefined

const filters = reactive({
  q: '',
  status: '' as KnowledgeSourceStatus | '',
  productId: '',
  page: 1,
  size: 10,
})

function syncFromRoute() {
  filters.q = typeof route.query.q === 'string' ? route.query.q : ''
  filters.status = (typeof route.query.status === 'string' ? route.query.status : '') as
    | KnowledgeSourceStatus
    | ''
  filters.productId = typeof route.query.productId === 'string' ? route.query.productId : ''
  filters.page = Number(route.query.page || 1) || 1
}

function pushQuery() {
  router.replace({
    query: {
      q: filters.q || undefined,
      status: filters.status || undefined,
      productId: filters.productId || undefined,
      page: String(filters.page),
    },
  })
}

/** 读取分页结果并替换列表；silent 用于轮询，避免每次刷新都显示加载遮罩。 */
async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const res = await listKnowledgeSources({
      q: filters.q,
      status: filters.status || undefined,
      productId: filters.productId || undefined,
      page: filters.page,
      size: filters.size,
    })
    items.value = res.items
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function apply() {
  filters.page = 1
  pushQuery()
}

function tone(status: KnowledgeSourceStatus) {
  if (status === 'ACTIVE') return 'status-tag--success'
  if (status === 'FAILED') return 'status-tag--danger'
  if (status === 'NEEDS_REVIEW') return 'status-tag--warning'
  if (status === 'PARSING' || status === 'INDEXING' || status === 'UPLOADED') return 'status-tag--info'
  return 'status-tag--muted'
}

function goJob(row: KnowledgeSource | Record<string, unknown>) {
  const item = row as KnowledgeSource
  router.push(`/admin/knowledge/jobs/${item.jobId}`)
}

function formatSize(n: number) {
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / 1024 / 1024).toFixed(2)} MB`
}

/** 恢复 URL 条件并首载；每 1.5 秒仅对上传/解析/索引中的可见来源刷新，卸载停止轮询。 */
onMounted(async () => {
  syncFromRoute()
  await load()
  pollTimer = window.setInterval(() => {
    if (items.value.some((s) => ['UPLOADED', 'PARSING', 'INDEXING'].includes(s.status))) {
      load(true)
    }
  }, 1500)
})

onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})

watch(
  () => route.query,
  () => {
    syncFromRoute()
    load()
  },
)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B06"
      title="知识列表"
      description="展示来源文件、绑定商品、版本与内容 hash。失败项可直达任务详情重试。"
    >
      <template #actions>
        <el-button class="btn-brand" @click="router.push('/admin/knowledge/jobs')">
          上传 / 任务
        </el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="filters.q"
        clearable
        placeholder="文件名 / 商品 / ID"
        style="width: 220px"
        @keyup.enter="apply"
      />
      <el-select v-model="filters.status" clearable placeholder="状态" style="width: 140px">
        <el-option
          v-for="(label, key) in SOURCE_STATUS_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-input
        v-model="filters.productId"
        clearable
        placeholder="productId"
        style="width: 140px"
        @keyup.enter="apply"
      />
      <el-button class="btn-brand" @click="apply">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载知识来源…" />
    <EmptyState
      v-else-if="!items.length"
      title="暂无知识来源"
      description="可上传 PDF / DOCX / HTML 文档。"
      action-text="去上传"
      @action="router.push('/admin/knowledge/jobs')"
    />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="来源文件" min-width="220">
          <template #default="{ row }">
            <strong>{{ row.fileName }}</strong>
            <p class="typo-caption mono">{{ row.id }} · {{ row.fileType }} · {{ formatSize(row.sizeBytes) }}</p>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="160">
          <template #default="{ row }">
            <span v-if="row.productTitle">{{ row.productTitle }}</span>
            <span v-else class="typo-caption">未绑定</span>
            <p v-if="row.productId" class="typo-caption mono">{{ row.productId }}</p>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="80">
          <template #default="{ row }">
            <span class="mono">v{{ row.version }}</span>
          </template>
        </el-table-column>
        <el-table-column label="Hash" min-width="140">
          <template #default="{ row }">
            <span class="mono">{{ row.contentHash }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="status-tag" :class="tone(row.status as KnowledgeSourceStatus)">
              {{ SOURCE_STATUS_LABEL[row.status as KnowledgeSourceStatus] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.updatedAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="goJob(row)">任务详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          background
          layout="total, prev, pager, next"
          :total="total"
          :current-page="filters.page"
          :page-size="filters.size"
          @current-change="
            (p: number) => {
              filters.page = p
              pushQuery()
            }
          "
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

strong {
  font-size: 14px;
}

p {
  margin: 2px 0 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 8px 4px;
}
</style>
