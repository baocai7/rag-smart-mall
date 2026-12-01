<script setup lang="ts">
/** 本地演示审计列表，筛选条件保存在 URL；详情只展示已有 before/after 对象，不查询额外审计证据。 */
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listAuditLogs } from '@/api/platform'
import type { AuditAction, AuditLog } from '@/types/platform'
import { AUDIT_ACTION_LABEL } from '@/types/platform'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const items = ref<AuditLog[]>([])
const total = ref(0)
const detail = ref<AuditLog | null>(null)
const detailOpen = ref(false)

function openDetail(row: AuditLog | Record<string, unknown>) {
  detail.value = row as AuditLog
  detailOpen.value = true
}

const filters = reactive({
  q: '',
  actor: '',
  action: '' as AuditAction | '',
  traceId: '',
  page: 1,
  size: 10,
})

/** 从 URL 恢复关键词、操作者、动作、traceId 和页码，便于刷新后继续排查。 */
function syncFromRoute() {
  filters.q = typeof route.query.q === 'string' ? route.query.q : ''
  filters.actor = typeof route.query.actor === 'string' ? route.query.actor : ''
  filters.action = (typeof route.query.action === 'string' ? route.query.action : '') as
    | AuditAction
    | ''
  filters.traceId = typeof route.query.traceId === 'string' ? route.query.traceId : ''
  filters.page = Number(route.query.page || 1) || 1
}

function pushQuery() {
  router.replace({
    query: {
      q: filters.q || undefined,
      actor: filters.actor || undefined,
      action: filters.action || undefined,
      traceId: filters.traceId || undefined,
      page: String(filters.page),
    },
  })
}

/** 读取 platform API 当前转发的本地审计分页；finally 退出加载态，异常继续向调用方传播。 */
async function load() {
  loading.value = true
  try {
    const res = await listAuditLogs({
      q: filters.q,
      actor: filters.actor || undefined,
      action: filters.action || undefined,
      traceId: filters.traceId || undefined,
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

/** 将差异对象格式化为 JSON；缺失时显示占位符，不推导未记录的字段。 */
function formatDiff(obj?: Record<string, unknown>) {
  if (!obj) return '—'
  return JSON.stringify(obj, null, 2)
}

onMounted(() => {
  syncFromRoute()
  load()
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
      page-id="B25"
      title="审计日志"
      description="登录、权限、配置、清缓存、任务重试与导出。只读；before/after 结构化展示，敏感原文已脱敏。"
    />

    <div class="filters">
      <el-input
        v-model="filters.q"
        clearable
        placeholder="摘要 / 目标"
        style="width: 180px"
        @keyup.enter="apply"
      />
      <el-input
        v-model="filters.actor"
        clearable
        placeholder="操作者"
        style="width: 120px"
        @keyup.enter="apply"
      />
      <el-select v-model="filters.action" clearable placeholder="动作" style="width: 140px">
        <el-option
          v-for="(label, key) in AUDIT_ACTION_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-input
        v-model="filters.traceId"
        clearable
        placeholder="traceId"
        style="width: 180px"
        @keyup.enter="apply"
      />
      <el-button class="btn-brand" @click="apply">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载审计…" />
    <EmptyState
      v-else-if="!items.length"
      title="无匹配审计"
      action-text="清空筛选"
      @action="
        () => {
          filters.q = ''
          filters.actor = ''
          filters.action = ''
          filters.traceId = ''
          apply()
        }
      "
    />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.createdAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作者" width="100" prop="actor" />
        <el-table-column label="动作" width="120">
          <template #default="{ row }">
            {{ AUDIT_ACTION_LABEL[row.action as AuditAction] }}
          </template>
        </el-table-column>
        <el-table-column label="目标 / 摘要" min-width="220">
          <template #default="{ row }">
            <strong>{{ row.target }}</strong>
            <p class="typo-caption">{{ row.summary }}</p>
          </template>
        </el-table-column>
        <el-table-column label="traceId" min-width="160">
          <template #default="{ row }">
            <span class="mono">{{ row.traceId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="详情" width="90" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openDetail(row)">查看</el-button>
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

    <el-drawer v-model="detailOpen" title="审计详情" size="440px" @closed="detail = null">
      <template v-if="detail">
        <p><strong>动作</strong> {{ AUDIT_ACTION_LABEL[detail.action] }}</p>
        <p><strong>操作者</strong> {{ detail.actor }}</p>
        <p><strong>目标</strong> {{ detail.target }}</p>
        <p><strong>摘要</strong> {{ detail.summary }}</p>
        <p class="mono"><strong>traceId</strong> {{ detail.traceId }}</p>
        <p class="mono"><strong>时间</strong> {{ new Date(detail.createdAt).toLocaleString('zh-CN') }}</p>
        <h4>变更前</h4>
        <pre>{{ formatDiff(detail.before) }}</pre>
        <h4>变更后</h4>
        <pre>{{ formatDiff(detail.after) }}</pre>
      </template>
    </el-drawer>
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

p {
  margin: 2px 0 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 8px 4px;
}

h4 {
  margin: 16px 0 6px;
  font-size: 13px;
}

pre {
  margin: 0;
  padding: 10px;
  background: var(--bg-muted, #f0eeea);
  border-radius: 8px;
  font-family: var(--font-mono);
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
