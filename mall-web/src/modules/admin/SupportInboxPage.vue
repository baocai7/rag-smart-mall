<script setup lang="ts">
/** 客服咨询演示队列，URL 记录筛选条件；当前 support API 读取本地摘要，尚无实际人工会话接管。 */
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listConsultTickets } from '@/api/support'
import type { ConsultIntent, ConsultTicket, Satisfaction } from '@/types/support'
import { INTENT_LABEL, SATISFACTION_LABEL } from '@/types/support'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const items = ref<ConsultTicket[]>([])
const total = ref(0)

const filters = reactive({
  q: '',
  intent: '' as ConsultIntent | '',
  satisfaction: '' as Satisfaction | '',
  hitKnowledge: '' as '' | 'yes' | 'no',
  toolFailed: '' as '' | 'yes' | 'no',
  page: 1,
  size: 10,
})

function syncFromRoute() {
  filters.q = typeof route.query.q === 'string' ? route.query.q : ''
  filters.intent = (typeof route.query.intent === 'string' ? route.query.intent : '') as
    | ConsultIntent
    | ''
  filters.satisfaction = (
    typeof route.query.satisfaction === 'string' ? route.query.satisfaction : ''
  ) as Satisfaction | ''
  filters.hitKnowledge = (
    typeof route.query.hitKnowledge === 'string' ? route.query.hitKnowledge : ''
  ) as '' | 'yes' | 'no'
  filters.toolFailed = (
    typeof route.query.toolFailed === 'string' ? route.query.toolFailed : ''
  ) as '' | 'yes' | 'no'
  filters.page = Number(route.query.page || 1) || 1
}

function pushQuery() {
  router.replace({
    query: {
      q: filters.q || undefined,
      intent: filters.intent || undefined,
      satisfaction: filters.satisfaction || undefined,
      hitKnowledge: filters.hitKnowledge || undefined,
      toolFailed: filters.toolFailed || undefined,
      page: String(filters.page),
    },
  })
}

/** 按筛选条件读取本地分页，finally 退出加载态；本函数没有单独捕获查询失败。 */
async function load() {
  loading.value = true
  try {
    const res = await listConsultTickets({
      q: filters.q,
      intent: filters.intent || undefined,
      satisfaction: filters.satisfaction || undefined,
      hitKnowledge: filters.hitKnowledge || undefined,
      toolFailed: filters.toolFailed || undefined,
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

function statusTone(status: ConsultTicket['status']) {
  if (status === 'OPEN') return 'status-tag--warning'
  if (status === 'TAKEN') return 'status-tag--info'
  return 'status-tag--muted'
}

/** 仅提示后续规划并用 highlight 查询参数标记队列项，不建立客服接管连接。 */
function goTakeover(row: ConsultTicket | Record<string, unknown>) {
  const item = row as ConsultTicket
  ElMessage.info('B15 会话接管台将在后续周次实现；当前可查看队列摘要。')
  router.push({
    path: '/admin/support/inbox',
    query: { ...route.query, highlight: item.id },
  })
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
      page-id="B14"
      title="咨询队列"
      description="按意图、满意度、知识命中与工具失败筛选。用户标识已脱敏；完整接管台（B15）后续接入。"
    />

    <div class="filters">
      <el-input
        v-model="filters.q"
        clearable
        placeholder="摘要 / 会话 / 用户"
        style="width: 200px"
        @keyup.enter="apply"
      />
      <el-select v-model="filters.intent" clearable placeholder="意图" style="width: 130px">
        <el-option v-for="(label, key) in INTENT_LABEL" :key="key" :label="label" :value="key" />
      </el-select>
      <el-select v-model="filters.satisfaction" clearable placeholder="满意度" style="width: 120px">
        <el-option
          v-for="(label, key) in SATISFACTION_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-select v-model="filters.hitKnowledge" clearable placeholder="知识命中" style="width: 120px">
        <el-option label="已命中" value="yes" />
        <el-option label="未命中" value="no" />
      </el-select>
      <el-select v-model="filters.toolFailed" clearable placeholder="工具失败" style="width: 120px">
        <el-option label="有失败" value="yes" />
        <el-option label="无失败" value="no" />
      </el-select>
      <el-button class="btn-brand" @click="apply">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载咨询队列…" />
    <EmptyState
      v-else-if="!items.length"
      title="无匹配咨询"
      description="调整筛选条件后重试。"
      action-text="清空筛选"
      @action="
        () => {
          filters.q = ''
          filters.intent = ''
          filters.satisfaction = ''
          filters.hitKnowledge = ''
          filters.toolFailed = ''
          apply()
        }
      "
    />
    <div v-else class="panel">
      <el-table
        :data="items"
        :row-class-name="
          ({ row }: { row: ConsultTicket }) =>
            row.id === route.query.highlight ? 'is-highlight' : ''
        "
      >
        <el-table-column label="会话" min-width="200">
          <template #default="{ row }">
            <strong>{{ row.summary }}</strong>
            <p class="mono">{{ row.id }} · {{ row.sessionId }}</p>
            <p class="typo-caption">{{ row.userMask }}</p>
          </template>
        </el-table-column>
        <el-table-column label="意图" width="110">
          <template #default="{ row }">
            {{ INTENT_LABEL[row.intent as ConsultIntent] }}
          </template>
        </el-table-column>
        <el-table-column label="知识" width="90">
          <template #default="{ row }">
            <span
              class="status-tag"
              :class="row.hitKnowledge ? 'status-tag--success' : 'status-tag--muted'"
            >
              {{ row.hitKnowledge ? '命中' : '未命中' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="工具" width="100">
          <template #default="{ row }">
            <span
              class="status-tag"
              :class="row.toolFailed ? 'status-tag--danger' : 'status-tag--success'"
            >
              {{ row.toolFailed ? '失败' : '正常' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="满意度" width="100">
          <template #default="{ row }">
            {{ SATISFACTION_LABEL[row.satisfaction as Satisfaction] }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <span class="status-tag" :class="statusTone(row.status)">
              {{ row.status === 'OPEN' ? '待处理' : row.status === 'TAKEN' ? '接管中' : '已关闭' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="最近消息" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.lastMessageAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="goTakeover(row)">查看</el-button>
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

p {
  margin: 2px 0 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 8px 4px;
}

:deep(.is-highlight) {
  background: var(--brand-soft) !important;
}
</style>
