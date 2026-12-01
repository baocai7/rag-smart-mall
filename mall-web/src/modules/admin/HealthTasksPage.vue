<script setup lang="ts">
/** 平台健康与失败任务演示页，当前 platform API 返回本地合成快照；展示不构成真实依赖探测。 */
import { onMounted, onUnmounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { clearPlatformCache, getHealthSnapshot, retryFailedTask } from '@/api/platform'
import { useAuthStore } from '@/stores/auth'
import type { FailedTask, HealthComponent, HealthStatus, QueueStat } from '@/types/platform'
import { HEALTH_LABEL } from '@/types/platform'

const auth = useAuthStore()
const loading = ref(true)
const paused = ref(false)
const clearing = ref(false)
const busyTask = ref('')
const components = ref<HealthComponent[]>([])
const queues = ref<QueueStat[]>([])
const failedTasks = ref<FailedTask[]>([])
let timer: number | undefined

function actor() {
  return auth.adminUser?.account || 'admin'
}

function tone(status: HealthStatus) {
  if (status === 'UP') return 'status-tag--success'
  if (status === 'DEGRADED') return 'status-tag--warning'
  return 'status-tag--danger'
}

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const snap = await getHealthSnapshot()
    components.value = snap.components
    queues.value = snap.queues
    failedTasks.value = snap.failedTasks
  } finally {
    loading.value = false
  }
}

/** 先清理旧轮询，再每 4 秒刷新；paused 只暂停后续 tick，不中止已经开始的请求。 */
function startPoll() {
  stopPoll()
  timer = window.setInterval(() => {
    if (!paused.value) load(true)
  }, 4000)
}

function stopPoll() {
  if (timer) {
    window.clearInterval(timer)
    timer = undefined
  }
}

/** 调用演示重试入口后刷新快照；本地实现仅调整失败列表和统计，不运行真实任务。 */
async function onRetry(row: FailedTask | Record<string, unknown>) {
  const task = row as FailedTask
  busyTask.value = task.id
  try {
    await retryFailedTask(task.id, actor())
    ElMessage.success('已重新入队')
    await load(true)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '重试失败')
  } finally {
    busyTask.value = ''
  }
}

/** 要求精确输入确认文案后调用入口；当前 Mock 仅写本地审计，不清理服务端缓存。 */
async function onClearCache() {
  try {
    const { value } = await ElMessageBox.prompt(
      '将清理配置/RBAC/检索短 TTL 缓存。请输入确认文案：清理平台缓存',
      '清缓存确认',
      {
        confirmButtonText: '清理',
        cancelButtonText: '取消',
        inputPattern: /^清理平台缓存$/,
        inputErrorMessage: '请精确输入：清理平台缓存',
      },
    )
    if (value !== '清理平台缓存') return
    clearing.value = true
    await clearPlatformCache(actor())
    ElMessage.success('缓存已清理（已记入审计）')
  } catch {
    /* cancelled */
  } finally {
    clearing.value = false
  }
}

onMounted(async () => {
  await load()
  startPoll()
})

onUnmounted(stopPoll)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B24"
      title="健康与任务"
      description="组件 UP/DEGRADED/DOWN、队列积压与失败任务重试。定时刷新可暂停；清缓存需确认文案。"
    >
      <template #actions>
        <el-button @click="paused = !paused">{{ paused ? '继续刷新' : '暂停刷新' }}</el-button>
        <el-button @click="load()">立即刷新</el-button>
        <el-button class="btn-action" :loading="clearing" @click="onClearCache">清缓存</el-button>
      </template>
    </AdminPageHeader>

    <PageLoading v-if="loading" text="拉取健康快照…" />
    <template v-else>
      <div class="health-grid">
        <article v-for="c in components" :key="c.id" class="health-card">
          <div class="health-top">
            <strong>{{ c.name }}</strong>
            <span class="status-tag" :class="tone(c.status)">{{ HEALTH_LABEL[c.status] }}</span>
          </div>
          <p class="mono">{{ c.latencyMs }} ms</p>
          <p class="typo-caption">{{ c.detail }}</p>
          <p class="mono checked">{{ new Date(c.checkedAt).toLocaleTimeString('zh-CN') }}</p>
        </article>
      </div>

      <section class="panel">
        <h3>队列积压</h3>
        <el-table :data="queues">
          <el-table-column prop="name" label="队列" min-width="160" />
          <el-table-column prop="pending" label="待处理" width="120" />
          <el-table-column prop="failed" label="失败" width="120" />
        </el-table>
      </section>

      <section class="panel">
        <h3>失败任务</h3>
        <EmptyState v-if="!failedTasks.length" title="暂无失败任务" description="队列健康。" />
        <el-table v-else :data="failedTasks">
          <el-table-column label="任务" min-width="200">
            <template #default="{ row }">
              <strong>{{ row.type }}</strong>
              <p class="mono">{{ row.id }} → {{ row.target }}</p>
            </template>
          </el-table-column>
          <el-table-column label="错误" min-width="220">
            <template #default="{ row }">
              <span class="typo-caption">{{ row.error }}</span>
            </template>
          </el-table-column>
          <el-table-column label="重试" width="80" prop="retries" />
          <el-table-column label="失败时间" width="160">
            <template #default="{ row }">
              <span class="mono">{{ new Date(row.failedAt).toLocaleString('zh-CN') }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button
                text
                type="primary"
                :loading="busyTask === row.id"
                @click="onRetry(row)"
              >
                重试
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </template>
  </div>
</template>

<style scoped>
.health-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.health-card {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 14px;
}

.health-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 14px;
}

.panel h3 {
  margin: 0 0 10px;
  font-size: 15px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

.checked {
  margin-top: 8px;
}

p {
  margin: 2px 0 0;
}
</style>
