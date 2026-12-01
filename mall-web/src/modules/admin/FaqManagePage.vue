<script setup lang="ts">
/** FAQ 演示管理，商品关联选项直接取合成目录；FAQ 保存/发布由本地 support Mock 实现，不触发真实知识入库。 */
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listFaqs, saveFaq, transitionFaq } from '@/api/support'
import { demoProductDetails } from '@/mocks/demo-data'
import type { FaqItem, FaqStatus } from '@/types/support'
import { FAQ_STATUS_LABEL } from '@/types/support'

const loading = ref(true)
const busyId = ref('')
const statusFilter = ref<FaqStatus | ''>('')
const items = ref<FaqItem[]>([])
let pollTimer: number | undefined

const drawerOpen = ref(false)
const saving = ref(false)
const form = reactive({
  id: '',
  question: '',
  answer: '',
  productIds: [] as string[],
})

/** 轮询可静默刷新以避免重复显示加载遮罩；状态筛选只在发起查询时生效。 */
async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    items.value = await listFaqs(statusFilter.value || undefined)
  } finally {
    loading.value = false
  }
}

function tone(status: FaqStatus) {
  if (status === 'PUBLISHED') return 'status-tag--success'
  if (status === 'PENDING_REVIEW') return 'status-tag--warning'
  if (status === 'DISABLED') return 'status-tag--muted'
  return 'status-tag--info'
}

function indexTone(s: FaqItem['indexJobStatus']) {
  if (s === 'SUCCESS') return 'status-tag--success'
  if (s === 'RUNNING') return 'status-tag--info'
  if (s === 'FAILED') return 'status-tag--danger'
  return 'status-tag--muted'
}

function openCreate() {
  form.id = ''
  form.question = ''
  form.answer = ''
  form.productIds = []
  drawerOpen.value = true
}

function openEdit(row: FaqItem | Record<string, unknown>) {
  const item = row as FaqItem
  form.id = item.id
  form.question = item.question
  form.answer = item.answer
  form.productIds = [...item.productIds]
  drawerOpen.value = true
}

async function onSave() {
  saving.value = true
  try {
    await saveFaq({
      id: form.id || undefined,
      question: form.question,
      answer: form.answer,
      productIds: form.productIds,
    })
    ElMessage.success('已保存')
    drawerOpen.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

/** 提交、发布或停用指定 FAQ，busyId 用于标识当前操作行；错误提示后释放忙碌态。 */
async function act(row: FaqItem | Record<string, unknown>, action: 'submit' | 'publish' | 'disable') {
  const item = row as FaqItem
  busyId.value = item.id
  try {
    await transitionFaq(item.id, action)
    ElMessage.success(action === 'publish' ? '已发布，索引任务执行中' : '状态已更新')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  } finally {
    busyId.value = ''
  }
}

/** 初次查询后每秒检查当前列表，仅有 RUNNING 索引任务时刷新；卸载时清理间隔定时器。 */
onMounted(async () => {
  await load()
  pollTimer = window.setInterval(() => {
    if (items.value.some((f) => f.indexJobStatus === 'RUNNING')) load(true)
  }, 1000)
})

onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B16"
      title="FAQ 管理"
      description="草稿 → 审核 → 发布。发布后展示 indexJob 状态；适用商品可选，留空表示通用。"
    >
      <template #actions>
        <el-button class="btn-brand" @click="openCreate">新建 FAQ</el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-select
        v-model="statusFilter"
        clearable
        placeholder="状态"
        style="width: 140px"
        @change="load()"
      >
        <el-option
          v-for="(label, key) in FAQ_STATUS_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-button @click="load()">刷新</el-button>
    </div>

    <PageLoading v-if="loading" text="加载 FAQ…" />
    <EmptyState
      v-else-if="!items.length"
      title="暂无 FAQ"
      action-text="新建"
      @action="openCreate"
    />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="问题 / 答案" min-width="280">
          <template #default="{ row }">
            <strong>{{ row.question }}</strong>
            <p class="typo-caption clamp">{{ row.answer }}</p>
            <p class="mono">{{ row.id }} · v{{ row.version }}</p>
          </template>
        </el-table-column>
        <el-table-column label="适用商品" width="140">
          <template #default="{ row }">
            <span v-if="!row.productIds.length" class="typo-caption">通用</span>
            <span v-else class="mono">{{ row.productIds.join(', ') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-tag" :class="tone(row.status as FaqStatus)">
              {{ FAQ_STATUS_LABEL[row.status as FaqStatus] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="索引任务" width="110">
          <template #default="{ row }">
            <span class="status-tag" :class="indexTone(row.indexJobStatus)">
              {{
                row.indexJobStatus === 'IDLE'
                  ? '空闲'
                  : row.indexJobStatus === 'RUNNING'
                    ? '同步中'
                    : row.indexJobStatus === 'SUCCESS'
                      ? '已同步'
                      : '失败'
              }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.updatedAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="row.status === 'DRAFT' || row.status === 'DISABLED'"
              text
              type="primary"
              :loading="busyId === row.id"
              @click="act(row, 'submit')"
            >
              提交审核
            </el-button>
            <el-button
              v-if="row.status === 'PENDING_REVIEW' || row.status === 'DISABLED'"
              text
              type="primary"
              :loading="busyId === row.id"
              @click="act(row, 'publish')"
            >
              发布
            </el-button>
            <el-button
              v-if="row.status === 'PUBLISHED'"
              text
              type="danger"
              :loading="busyId === row.id"
              @click="act(row, 'disable')"
            >
              停用
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="drawerOpen" :title="form.id ? '编辑 FAQ' : '新建 FAQ'" size="460px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="问题" required>
          <el-input v-model="form.question" maxlength="120" show-word-limit />
        </el-form-item>
        <el-form-item label="答案" required>
          <el-input
            v-model="form.answer"
            type="textarea"
            :autosize="{ minRows: 5, maxRows: 12 }"
            maxlength="2000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="适用商品">
          <el-select
            v-model="form.productIds"
            multiple
            clearable
            filterable
            placeholder="不选则为通用 FAQ"
            style="width: 100%"
          >
            <el-option
              v-for="p in demoProductDetails"
              :key="p.id"
              :label="`${p.title} (${p.id})`"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
        <el-button class="btn-brand" style="width: 100%" :loading="saving" @click="onSave">
          保存
        </el-button>
      </el-form>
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

.clamp {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin: 4px 0 2px;
}

p {
  margin: 2px 0 0;
}
</style>
