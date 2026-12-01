<script setup lang="ts">
/** 展示本地模拟入库任务、关联知识源、时间线与切片；错误统一映射为 notFound 展示，并非已确认 HTTP 404。 */
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { getKnowledgeJob, getKnowledgeSource, retryKnowledgeJob } from '@/api/knowledge'
import type { KnowledgeJob, KnowledgeJobStatus, KnowledgeSource } from '@/types/knowledge'
import { JOB_STATUS_LABEL, SOURCE_STATUS_LABEL } from '@/types/knowledge'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const retrying = ref(false)
const notFound = ref(false)
const job = ref<KnowledgeJob | null>(null)
const source = ref<KnowledgeSource | null>(null)
let pollTimer: number | undefined

const canRetry = computed(
  () => job.value?.status === 'FAILED' || source.value?.status === 'FAILED',
)

/** 先读任务再用 sourceId 查来源；任一步失败均清空两者，避免混用不同任务的数据。 */
async function load(silent = false) {
  if (!silent) loading.value = true
  notFound.value = false
  try {
    job.value = await getKnowledgeJob(String(route.params.jobId))
    source.value = await getKnowledgeSource(job.value.sourceId)
  } catch {
    notFound.value = true
    job.value = null
    source.value = null
  } finally {
    loading.value = false
  }
}

/** 仅在已有任务时发起重试，再刷新来源；是否可重试仍由 Mock 数据层判断。 */
async function onRetry() {
  if (!job.value) return
  retrying.value = true
  try {
    job.value = await retryKnowledgeJob(job.value.id)
    source.value = await getKnowledgeSource(job.value.sourceId)
    ElMessage.success('已重新排队')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '重试失败')
  } finally {
    retrying.value = false
  }
}

/** 首次加载后每秒仅在 RUNNING/QUEUED 时刷新；离开页面停止轮询，模拟流水线由数据层继续调度。 */
onMounted(async () => {
  await load()
  pollTimer = window.setInterval(() => {
    if (job.value && (job.value.status === 'RUNNING' || job.value.status === 'QUEUED')) {
      load(true)
    }
  }, 1000)
})

onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})

watch(
  () => route.params.jobId,
  () => load(),
)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B07"
      title="任务详情"
      description="时间线展示受理→解析→索引→激活；失败可重试。分块预览用于核对 RAG 引用内容。"
    >
      <template #actions>
        <el-button @click="router.push('/admin/knowledge/jobs')">任务列表</el-button>
        <el-button @click="router.push('/admin/knowledge/sources')">知识列表</el-button>
        <el-button
          v-if="canRetry"
          class="btn-brand"
          :loading="retrying"
          @click="onRetry"
        >
          重试任务
        </el-button>
      </template>
    </AdminPageHeader>

    <PageLoading v-if="loading" text="加载任务…" />
    <ErrorState
      v-else-if="notFound"
      title="任务不存在"
      retry-text="返回列表"
      @retry="router.push('/admin/knowledge/jobs')"
    />

    <template v-else-if="job">
      <div class="summary panel">
        <div>
          <p class="typo-micro">任务</p>
          <strong>{{ job.fileName }}</strong>
          <p class="mono">{{ job.id }}</p>
        </div>
        <div>
          <span class="status-tag status-tag--info">
            {{ JOB_STATUS_LABEL[job.status as KnowledgeJobStatus] }}
          </span>
          <el-progress :percentage="job.progress" style="width: 180px; margin-top: 8px" />
        </div>
        <div v-if="source">
          <p class="typo-micro">来源状态</p>
          <span class="status-tag status-tag--success">
            {{ SOURCE_STATUS_LABEL[source.status] }}
          </span>
          <p class="typo-caption">
            {{ source.productTitle || '未绑定商品' }}
            <span v-if="source.productId" class="mono"> · {{ source.productId }}</span>
          </p>
        </div>
      </div>

      <div v-if="job.failReason" class="fail panel">
        <p class="typo-micro">失败原因</p>
        <strong>{{ job.failReason }}</strong>
      </div>

      <div class="layout">
        <section class="panel">
          <h2 class="typo-h3">进度时间线</h2>
          <el-timeline>
            <el-timeline-item
              v-for="(ev, i) in job.timeline"
              :key="i"
              :timestamp="new Date(ev.at).toLocaleString('zh-CN')"
              placement="top"
            >
              <strong>{{ ev.label }}</strong>
              <p v-if="ev.detail" class="typo-caption">{{ ev.detail }}</p>
            </el-timeline-item>
          </el-timeline>
        </section>

        <section class="panel">
          <h2 class="typo-h3">引用预览（分块）</h2>
          <p v-if="!job.chunks.length" class="typo-caption">任务完成后显示可引用分块。</p>
          <article v-for="c in job.chunks" :key="c.id" class="chunk">
            <header>
              <span class="typo-micro">页/节 {{ c.page }}</span>
              <span class="mono">{{ c.id }}</span>
            </header>
            <p>{{ c.content }}</p>
          </article>
        </section>
      </div>
    </template>
  </div>
</template>

<style scoped>
.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 16px;
  margin-bottom: 14px;
}

.summary {
  display: grid;
  grid-template-columns: 1.4fr 1fr 1fr;
  gap: 16px;
  align-items: start;
}

.summary p,
.fail p {
  margin: 0 0 4px;
}

.summary strong {
  font-size: 18px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--ink-secondary);
}

.fail {
  border-left: 3px solid var(--danger);
  background: #fef2f2;
}

.fail strong {
  color: var(--danger);
}

.layout {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

h2 {
  margin: 0 0 12px;
}

.chunk {
  border: 1px solid var(--border);
  border-left: 3px solid var(--ai);
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 10px;
  background: var(--ai-soft);
}

.chunk header {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.chunk p {
  margin: 0;
  line-height: 1.55;
  color: var(--ink);
  font-size: 13px;
}

@media (max-width: 900px) {
  .summary,
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
