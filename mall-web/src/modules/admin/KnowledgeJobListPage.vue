<script setup lang="ts">
/** 本地知识任务演示列表；上传表单只提交文件名、大小和关联商品，不选择或传输真实文件内容。 */
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listKnowledgeJobs, uploadKnowledgeSource } from '@/api/knowledge'
import { demoProductDetails } from '@/mocks/demo-data'
import type { KnowledgeJob, KnowledgeJobStatus } from '@/types/knowledge'
import { JOB_STATUS_LABEL } from '@/types/knowledge'

const router = useRouter()
const loading = ref(true)
const uploading = ref(false)
const jobs = ref<KnowledgeJob[]>([])
const q = ref('')
const drawer = ref(false)
const form = reactive({
  fileName: '智听 Pro FAQ.pdf',
  sizeMb: 1.2,
  productId: demoProductDetails[0]?.id || '',
})
let pollTimer: number | undefined

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    jobs.value = await listKnowledgeJobs(q.value)
  } finally {
    loading.value = false
  }
}

function tone(status: KnowledgeJobStatus) {
  if (status === 'SUCCEEDED') return 'status-tag--success'
  if (status === 'FAILED') return 'status-tag--danger'
  if (status === 'RUNNING' || status === 'QUEUED') return 'status-tag--info'
  return 'status-tag--muted'
}

function goDetail(row: KnowledgeJob | Record<string, unknown>) {
  router.push(`/admin/knowledge/jobs/${(row as KnowledgeJob).id}`)
}

/** 用 MiB 换算得到 sizeBytes，调用模拟受理入口；成功后跳到任务详情查看定时推进的状态。 */
async function onUpload() {
  uploading.value = true
  try {
    const job = await uploadKnowledgeSource({
      fileName: form.fileName.trim(),
      sizeBytes: Math.round(form.sizeMb * 1024 * 1024),
      productId: form.productId || undefined,
    })
    ElMessage.success('上传已受理，任务异步执行中')
    drawer.value = false
    await load()
    router.push(`/admin/knowledge/jobs/${job.id}`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '上传失败')
  } finally {
    uploading.value = false
  }
}

/** 首载后按 1.2 秒间隔检查，仅列表含排队或运行任务时静默刷新；卸载清理间隔定时器。 */
onMounted(async () => {
  await load()
  pollTimer = window.setInterval(() => {
    if (jobs.value.some((j) => j.status === 'RUNNING' || j.status === 'QUEUED')) load(true)
  }, 1200)
})

onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})

watch(q, () => {
  /* filter on apply */
})
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B07"
      title="解析任务"
      description="支持 PDF / DOCX / HTML，单文件 ≤ 20MB。上传 2 秒内受理，进度异步更新；离开页面不取消任务。"
    >
      <template #actions>
        <el-button @click="router.push('/admin/knowledge/sources')">知识列表</el-button>
        <el-button class="btn-brand" @click="drawer = true">上传文档</el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="q"
        clearable
        placeholder="任务 ID / 文件名"
        style="width: 240px"
        @keyup.enter="load()"
      />
      <el-button class="btn-brand" @click="load()">查询</el-button>
      <el-button @click="load()">刷新</el-button>
    </div>

    <PageLoading v-if="loading" text="加载任务…" />
    <EmptyState v-else-if="!jobs.length" title="暂无任务" action-text="上传文档" @action="drawer = true" />
    <div v-else class="panel">
      <el-table :data="jobs">
        <el-table-column prop="id" label="任务 ID" width="170">
          <template #default="{ row }">
            <span class="mono">{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="fileName" label="文件" min-width="200" />
        <el-table-column label="进度" width="160">
          <template #default="{ row }">
            <el-progress :percentage="row.progress" :stroke-width="10" />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="status-tag" :class="tone(row.status as KnowledgeJobStatus)">
              {{ JOB_STATUS_LABEL[row.status as KnowledgeJobStatus] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.updatedAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="goDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="drawer" title="上传知识文档" size="420px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="文件名" required>
          <el-input v-model="form.fileName" placeholder="例：说明书.pdf" />
          <p class="typo-caption hint">演示环境用文件名模拟上传；含「损坏」将走失败链路。</p>
        </el-form-item>
        <el-form-item label="大小 (MB)">
          <el-input-number v-model="form.sizeMb" :min="0.01" :max="20" :step="0.1" />
        </el-form-item>
        <el-form-item label="绑定商品">
          <el-select v-model="form.productId" clearable filterable style="width: 100%">
            <el-option
              v-for="p in demoProductDetails"
              :key="p.id"
              :label="`${p.title} (${p.id})`"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
        <el-button class="btn-brand" style="width: 100%" :loading="uploading" @click="onUpload">
          提交上传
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
  font-size: 12px;
  color: var(--ink-secondary);
}

.hint {
  margin: 6px 0 0;
}
</style>
