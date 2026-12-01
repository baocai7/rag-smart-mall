<script setup lang="ts">
/** 商品索引同步演示，MySQL/ES 版本号来自本地演示状态；重建只是模拟延迟后更新版本，不连接搜索集群。 */
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listIndexSync, rebuildAllIndex, rebuildIndex } from '@/api/admin-catalog'
import type { IndexJobStatus, IndexSyncRow } from '@/types/admin-catalog'
import { INDEX_JOB_LABEL } from '@/types/admin-catalog'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const rows = ref<IndexSyncRow[]>([])
const q = ref('')
const busyId = ref('')
const rebuildingAll = ref(false)
let pollTimer: number | undefined

function syncFromRoute() {
  q.value = typeof route.query.q === 'string' ? route.query.q : ''
}

async function load() {
  loading.value = true
  try {
    rows.value = await listIndexSync(q.value)
  } finally {
    loading.value = false
  }
}

function apply() {
  router.replace({ query: { q: q.value || undefined } })
}

function tone(status: IndexSyncRow['jobStatus']) {
  if (status === 'SUCCESS') return 'status-tag--success'
  if (status === 'RUNNING') return 'status-tag--info'
  if (status === 'FAILED') return 'status-tag--danger'
  return 'status-tag--warning'
}

/** 重建指定商品，成功或失败均重新读取状态，最后释放行忙碌标记。 */
async function onRebuild(row: IndexSyncRow | Record<string, unknown>) {
  const item = row as IndexSyncRow
  busyId.value = item.productId
  try {
    await rebuildIndex(item.productId)
    ElMessage.success(`已重建 ${item.productId}`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '重建失败')
    await load()
  } finally {
    busyId.value = ''
  }
}

/** 精确文案确认后调用全量重建入口；catch 同时接收用户取消与调用失败。 */
async function onRebuildAll() {
  try {
    const { value } = await ElMessageBox.prompt(
      '全量重建会重写全部商品索引。请输入确认文案：重建全部索引',
      '全量重建确认',
      {
        confirmButtonText: '开始重建',
        cancelButtonText: '取消',
        inputPattern: /^重建全部索引$/,
        inputErrorMessage: '请精确输入：重建全部索引',
      },
    )
    if (value !== '重建全部索引') return
    rebuildingAll.value = true
    await rebuildAllIndex()
    ElMessage.success('全量重建完成')
    await load()
  } catch {
    /* cancelled */
  } finally {
    rebuildingAll.value = false
  }
}

/** 每 2 秒检查可见列表，仅存在 RUNNING 时请求刷新；卸载清理定时器，不取消已发出的请求。 */
function startPoll() {
  stopPoll()
  pollTimer = window.setInterval(() => {
    if (rows.value.some((r) => r.jobStatus === 'RUNNING')) {
      load()
    }
  }, 2000)
}

function stopPoll() {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = undefined
  }
}

onMounted(async () => {
  syncFromRoute()
  await load()
  startPoll()
})

onUnmounted(stopPoll)

watch(
  () => route.query.q,
  () => {
    syncFromRoute()
    load()
  },
)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B05"
      title="索引同步状态"
      description="对比 MySQL 与 ES 版本。单商品重建随时可用；全量重建需输入确认文案。"
    >
      <template #actions>
        <el-button class="btn-brand" :loading="rebuildingAll" @click="onRebuildAll">
          全量重建
        </el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="q"
        clearable
        placeholder="商品 ID / 标题"
        style="width: 240px"
        @keyup.enter="apply"
      />
      <el-button class="btn-brand" @click="apply">查询</el-button>
      <el-button @click="load">刷新</el-button>
    </div>

    <PageLoading v-if="loading" text="加载同步状态…" />
    <EmptyState v-else-if="!rows.length" title="无同步记录" description="调整关键词后重试。" />
    <div v-else class="panel">
      <el-table :data="rows">
        <el-table-column prop="productId" label="商品 ID" width="120">
          <template #default="{ row }">
            <span class="mono">{{ row.productId }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column label="MySQL" width="90">
          <template #default="{ row }">
            <span class="mono">v{{ row.mysqlVersion }}</span>
          </template>
        </el-table-column>
        <el-table-column label="ES" width="90">
          <template #default="{ row }">
            <span class="mono" :class="{ lag: row.mysqlVersion !== row.esVersion }">
              v{{ row.esVersion }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="最近同步" width="170">
          <template #default="{ row }">
            <span class="mono">
              {{ row.lastSyncedAt ? new Date(row.lastSyncedAt).toLocaleString('zh-CN') : '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="任务状态" width="110">
          <template #default="{ row }">
            <span class="status-tag" :class="tone(row.jobStatus as IndexJobStatus)">
              {{ INDEX_JOB_LABEL[row.jobStatus as IndexJobStatus] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="失败原因" min-width="160">
          <template #default="{ row }">
            <span v-if="row.lastError" class="err">{{ row.lastError }}</span>
            <span v-else class="typo-caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button
              text
              type="primary"
              :loading="busyId === row.productId || row.jobStatus === 'RUNNING'"
              :disabled="row.jobStatus === 'RUNNING'"
              @click="onRebuild(row)"
            >
              重建
            </el-button>
          </template>
        </el-table-column>
      </el-table>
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
  font-size: 12px;
  color: var(--ink-secondary);
}

.mono.lag {
  color: var(--warning);
  font-weight: 700;
}

.err {
  color: var(--danger);
  font-size: 12px;
}
</style>
