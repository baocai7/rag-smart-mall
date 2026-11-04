<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B14 咨询队列 —— 完整全功能高拟真流转与防冲突控制。
 * 严格对照原型 inbox.html 与 PRD 业务规则：
 * 1. 每个客服同一时间只允许一个活动工单（0/1 约束）
 * 2. AI 置信度低、用户点踩或主动请求人工时进入本队列，摘要严格脱敏
 * 3. 一键原子接管，无缝流转至 B15 会话接管台
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminCsApi,
  type ConsultTicket,
  type CsStats,
  type TicketPriority,
  type TicketTriggerReason,
} from '@/api/admin-cs'
import {
  formatTicketPriorityTag,
  canTakeoverTicket,
  DEMO_CS_STATS,
} from './inbox-data'

const router = useRouter()

const loading = ref(false)
const tickets = ref<ConsultTicket[]>([])
const activeTicketId = ref<string | null>(null)
const page = ref(1)
const pageSize = ref(20)

const stats = reactive<CsStats>({ ...DEMO_CS_STATS })

const filters = reactive({
  priority: '' as TicketPriority | '',
  triggerReason: '' as TicketTriggerReason | '',
  q: '',
})

const hasActiveTicket = computed(() => !!activeTicketId.value)

const highPriorityCount = computed(
  () => tickets.value.filter((t) => t.priority === 'HIGH' && t.status !== 'RESOLVED').length,
)

async function loadData() {
  loading.value = true
  try {
    activeTicketId.value = adminCsApi.getActiveTicketId()
    const [listRes, statsRes] = await Promise.all([
      adminCsApi.getInbox({
        priority: filters.priority || undefined,
        triggerReason: filters.triggerReason || undefined,
        q: filters.q || undefined,
      }),
      adminCsApi.getStats(),
    ])
    tickets.value = listRes.items
    Object.assign(stats, statsRes)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载咨询队列失败')
  } finally {
    loading.value = false
  }
}

function asTicket(row: unknown): ConsultTicket {
  return row as ConsultTicket
}

async function handleTakeover(ticket: ConsultTicket) {
  const check = canTakeoverTicket(activeTicketId.value, ticket.id)
  if (!check.allowed) {
    ElMessageBox.alert(
      check.reason || '根据平台坐席服务规范，每位客服同时只允许服务 1 个活动工单（0/1 互斥锁约束）。请先在会话接管台办结当前工单。',
      '坐席活动工单占位互斥 (0/1 约束)',
      {
        confirmButtonText: '前往我的当前工单',
        type: 'warning',
        callback: (action: string) => {
          if (action === 'confirm' && activeTicketId.value) {
            router.push(`/cs/takeover?ticketId=${encodeURIComponent(activeTicketId.value)}`)
          }
        },
      },
    )
    return
  }

  try {
    await adminCsApi.takeover(ticket.id)
    ElMessage.success(`已成功接管工单 #${ticket.id}！AI 自动托管已暂停，已为您直通会话工作台`)
    router.push(`/cs/takeover?ticketId=${encodeURIComponent(ticket.id)}`)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '接管失败')
  }
}

function goToTakeover(ticketId: string) {
  router.push(`/cs/takeover?ticketId=${encodeURIComponent(ticketId)}`)
}

onMounted(() => {
  loadData()
})
</script>

<template>
  <div data-functional-page="InboxSkeleton" class="admin-page cs-inbox-page">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">人工客服咨询队列</h1>
        <p class="caption">
          监控需人工介入的买家会话（AI 置信度低、连续点踩或买家主动召唤），实施坐席 0/1 互斥工单流转。
        </p>
      </div>
      <div class="admin-top__actions">
        <span
          class="agent-status-pill"
          :class="hasActiveTicket ? 'agent-status-pill--busy' : 'agent-status-pill--idle'"
        >
          <span class="status-pulse-dot"></span>
          <span>{{ hasActiveTicket ? `坐席忙碌 · 当前工单 #${activeTicketId} (1/1)` : '坐席空闲 · 可接单 (0/1)' }}</span>
        </span>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="loading"
          @click="loadData"
        >
          <Icon icon="solar:restart-linear" width="16" />
          <span>{{ loading ? '刷新中...' : '刷新队列' }}</span>
        </button>
      </div>
    </div>

    <!-- 4 卡片指标看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">待接管工单</span>
        <p class="num">{{ tickets.length }}</p>
        <span class="trend trend--neutral">队列中等待人工响应</span>
      </div>
      <div class="card stat-card">
        <span class="caption">高优先级加急</span>
        <p class="num" :style="highPriorityCount > 0 ? 'color: var(--danger)' : 'color: var(--success)'">
          {{ highPriorityCount }}
        </p>
        <span class="trend" :class="highPriorityCount > 0 ? 'trend--down' : 'trend--up'">
          {{ highPriorityCount > 0 ? '点踩不满或超时等待' : '暂无高危加急单' }}
        </span>
      </div>
      <div class="card stat-card">
        <span class="caption">今日人工接管量</span>
        <p class="num" style="color: var(--primary)">{{ stats.todayTakeoverCount }}</p>
        <span class="trend trend--up">平均响应 {{ stats.avgResponseSeconds }} 秒</span>
      </div>
      <div class="card stat-card">
        <span class="caption">AI 独立闭环率</span>
        <p class="num" style="color: var(--success, #16a34a)">{{ stats.aiResolutionRate }}</p>
        <span class="trend trend--up">大模型智能托管解决</span>
      </div>
    </div>

    <!-- 业务规则提示条 -->
    <div class="notice-strip mb-16">
      <Icon icon="solar:info-circle-bold" width="18" class="notice-strip-icon" />
      <span>每个坐席同一时刻仅锁定 1 个活动工单；AI 低置信度或点踩时自动触发入队，客户隐私数据全量脱敏展示。</span>
    </div>

    <!-- 检索与筛选面板 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <div class="priority-pills">
          <button
            type="button"
            class="pill-btn"
            :class="{ active: filters.priority === '' }"
            @click="filters.priority = ''; loadData()"
          >
            全部优先级
          </button>
          <button
            type="button"
            class="pill-btn pill-btn--high"
            :class="{ active: filters.priority === 'HIGH' }"
            @click="filters.priority = 'HIGH'; loadData()"
          >
            高危加急
          </button>
          <button
            type="button"
            class="pill-btn"
            :class="{ active: filters.priority === 'MEDIUM' }"
            @click="filters.priority = 'MEDIUM'; loadData()"
          >
            中等
          </button>
          <button
            type="button"
            class="pill-btn"
            :class="{ active: filters.priority === 'LOW' }"
            @click="filters.priority = 'LOW'; loadData()"
          >
            普通
          </button>
        </div>

        <el-select
          v-model="filters.triggerReason"
          placeholder="触发转人工原因"
          clearable
          style="width: 190px"
          @change="loadData"
        >
          <el-option label="全部触发原因" value="" />
          <el-option label="用户连续点踩" value="NEGATIVE_FEEDBACK" />
          <el-option label="低置信度（<0.5）" value="LOW_CONFIDENCE" />
          <el-option label="用户主动召唤人工" value="USER_REQUEST" />
        </el-select>

        <el-input
          v-model="filters.q"
          placeholder="搜索工单编号或脱敏问题摘要…"
          clearable
          style="width: 260px"
          @keyup.enter="loadData"
          @clear="loadData"
        >
          <template #prefix>
            <Icon icon="solar:magnifer-linear" width="15" style="color: #94a3b8" />
          </template>
        </el-input>
      </div>

      <div class="filter-actions">
        <button type="button" class="btn btn--primary btn--sm" @click="loadData">
          <Icon icon="solar:magnifer-linear" width="14" />
          <span>查询</span>
        </button>
      </div>
    </div>

    <!-- 咨询工单表格卡片 -->
    <div class="card table-card mb-16">
      <el-table
        v-loading="loading"
        :data="tickets"
        stripe
        style="width: 100%"
        empty-text="当前队列暂无待接管咨询单据"
      >
        <el-table-column label="优先级" width="110" align="center">
          <template #default="{ row }">
            <span class="prio-tag" :class="formatTicketPriorityTag(row.priority).tagClass">
              {{ formatTicketPriorityTag(row.priority).label }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="工单会话" width="130">
          <template #default="{ row }">
            <span class="ticket-id">#{{ row.id }}</span>
          </template>
        </el-table-column>

        <el-table-column label="来源入口" width="150">
          <template #default="{ row }">
            <span class="channel-badge">{{ row.channel }}</span>
          </template>
        </el-table-column>

        <el-table-column label="脱敏会话摘要" min-width="260" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="summary-cell">
              <Icon icon="solar:chat-round-dots-linear" width="15" class="summary-icon" />
              <span class="summary-text">{{ row.maskedSummary }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="等待时间" width="110" align="center">
          <template #default="{ row }">
            <span class="wait-pill">
              <Icon icon="solar:clock-circle-linear" width="12" />
              <span>{{ row.waitTime }}</span>
            </span>
          </template>
        </el-table-column>

        <el-table-column label="触发原因" width="150" align="center">
          <template #default="{ row }">
            <span
              class="trigger-badge"
              :class="row.triggerReason === 'NEGATIVE_FEEDBACK' ? 'trigger-badge--red' : 'trigger-badge--gray'"
            >
              {{ row.triggerReasonLabel }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" fixed="right" align="center">
          <template #default="{ row }">
            <template v-if="row.status === 'IN_PROGRESS'">
              <button
                v-if="row.id === activeTicketId"
                type="button"
                class="btn-continue"
                @click="goToTakeover(row.id)"
              >
                <Icon icon="solar:headset-bold" width="13" />
                <span>继续服务</span>
              </button>
              <span v-else class="tag-busy">他人接管中</span>
            </template>
            <template v-else-if="row.status === 'RESOLVED'">
              <span class="tag-resolved">已办结归档</span>
            </template>
            <template v-else>
              <button
                type="button"
                class="btn-takeover"
                :disabled="hasActiveTicket"
                :title="hasActiveTicket ? '坐席活动工单上限 1/1，请先办结当前工单' : '接管此会话'"
                @click="handleTakeover(asTicket(row))"
              >
                <Icon icon="solar:user-hand-up-bold" width="14" />
                <span>立即接管</span>
              </button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="tickets.length"
        unit-name="条咨询工单"
        @change="loadData"
      />
    </div>
  </div>
</template>

<style scoped>
.cs-inbox-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}

.agent-status-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 20px;
  font-size: 13px;
  font-weight: 500;
}
.agent-status-pill--idle {
  background: var(--bg);
  color: #15803d;
  border: 1px solid #bbf7d0;
}
.agent-status-pill--idle .status-pulse-dot {
  background: #16a34a;
}
.agent-status-pill--busy {
  background: var(--bg);
  color: #b45309;
  border: 1px solid #fde68a;
}
.agent-status-pill--busy .status-pulse-dot {
  background: #f59e0b;
}
.status-pulse-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  animation: pulse-dot 1.8s infinite;
}
@keyframes pulse-dot {
  0% { transform: scale(0.9); opacity: 0.8; }
  50% { transform: scale(1.3); opacity: 1; }
  100% { transform: scale(0.9); opacity: 0.8; }
}

.notice-strip {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 13px;
  color: #1e40af;
}
.notice-strip-icon {
  color: #2563eb;
  flex-shrink: 0;
}

.filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 14px 18px;
}
.filter-inputs,
.filter-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.priority-pills {
  display: flex;
  background: var(--bg);
  padding: 3px;
  border-radius: 6px;
  gap: 2px;
}
.pill-btn {
  border: none;
  background: transparent;
  padding: 5px 12px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-2);
  border-radius: 4px;
  cursor: pointer;
  transition: all 0.2s;
}
.pill-btn:hover {
  color: var(--ink);
}
.pill-btn.active {
  background: var(--surface);
  color: var(--ink);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.08);
}
.pill-btn--high.active {
  color: #dc2626;
}

/* 表格内样式 */
.prio-tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 600;
}
.ticket-id {
  font-family: monospace;
  font-weight: 600;
  color: var(--ink, #0f172a);
  font-size: 13px;
}
.channel-badge {
  font-size: 12px;
  color: var(--ink);
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 4px;
  border: 1px solid #e2e8f0;
}
.summary-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}
.summary-icon {
  color: var(--ink-2);
  flex-shrink: 0;
}
.summary-text {
  font-size: 13px;
  color: var(--ink, #1e293b);
}
.wait-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #b45309;
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 12px;
  border: 1px solid #fde68a;
}
.trigger-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
}
.trigger-badge--red {
  background: var(--bg);
  color: #dc2626;
  border: 1px solid #fecaca;
  font-weight: 600;
}
.trigger-badge--gray {
  background: var(--bg);
  color: var(--ink);
}

.btn-takeover {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  border: none;
  padding: 5px 12px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-takeover:hover:not(:disabled) {
  background: #1d4ed8;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.3);
}
.btn-takeover:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.btn-continue {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: #f59e0b;
  color: var(--on-accent-ink);
  border: none;
  padding: 5px 12px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}
.tag-busy {
  font-size: 12px;
  color: var(--ink-2);
}
.tag-resolved {
  font-size: 12px;
  color: #16a34a;
  font-weight: 600;
}
</style>
