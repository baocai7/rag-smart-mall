<script setup lang="ts">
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

const stats = reactive<CsStats>({ ...DEMO_CS_STATS })

const filters = reactive({
  priority: '' as TicketPriority | '',
  triggerReason: '' as TicketTriggerReason | '',
  q: '',
})

const hasActiveTicket = computed(() => !!activeTicketId.value)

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

async function handleTakeover(ticket: ConsultTicket) {
  const check = canTakeoverTicket(activeTicketId.value, ticket.id)
  if (!check.allowed) {
    ElMessageBox.alert(
      check.reason || '当前已有活动工单，请先处理完当前工单。',
      '活动工单占位冲突 (0/1 约束)',
      {
        confirmButtonText: '查看我的活动工单',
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
    ElMessage.success(`成功接管工单 #${ticket.id}，AI 已自动暂停回复`)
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
  <div class="admin-page inbox-page">
    <!-- 顶栏（严格对齐原型 admin-top） -->
    <div class="admin-top">
      <div>
        <span class="micro">客服与质量 · B14</span>
        <h1 class="h1">咨询队列</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span
          class="tag"
          :class="hasActiveTicket ? 'tag--amber' : 'tag--green'"
        >
          {{ hasActiveTicket ? `我在线 · 活动工单 1/1 (#${activeTicketId})` : '我在线 · 活动工单 0/1' }}
        </span>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="loadData"
        >
          {{ loading ? '刷新中...' : '刷新队列' }}
        </button>
      </div>
    </div>

    <!-- 业务规则提示（严格对照原型 notice notice--info） -->
    <div class="notice notice--info mb-16">
      每个客服同一时间只允许一个活动工单；AI 低置信度、用户点踩或主动请求人工时进入本队列，摘要已脱敏。
    </div>

    <!-- 筛选工具栏 -->
    <div class="card panel mb-16">
      <div class="filter-row">
        <el-radio-group v-model="filters.priority" size="small" @change="loadData">
          <el-radio-button label="">全部优先级</el-radio-button>
          <el-radio-button label="HIGH">高优先级</el-radio-button>
          <el-radio-button label="MEDIUM">中优先级</el-radio-button>
          <el-radio-button label="LOW">低优先级</el-radio-button>
        </el-radio-group>

        <el-select
          v-model="filters.triggerReason"
          placeholder="触发原因"
          clearable
          size="small"
          style="width: 170px"
          @change="loadData"
        >
          <el-option label="全部触发原因" value="" />
          <el-option label="用户连续点踩" value="NEGATIVE_FEEDBACK" />
          <el-option label="低置信度（<0.5）" value="LOW_CONFIDENCE" />
          <el-option label="用户主动请求" value="USER_REQUEST" />
        </el-select>

        <el-input
          v-model="filters.q"
          placeholder="搜索工单号或摘要…"
          clearable
          size="small"
          style="width: 220px"
          @keyup.enter="loadData"
          @clear="loadData"
        />

        <button type="button" class="btn btn--primary btn--sm" @click="loadData">
          查询
        </button>
      </div>
    </div>

    <!-- 咨询工单表格卡片（严格对照原型 card table-card 与 data） -->
    <div class="card table-card mb-16">
      <table class="data">
        <thead>
          <tr>
            <th>优先级</th>
            <th>会话</th>
            <th>来源</th>
            <th>脱敏摘要</th>
            <th>等待</th>
            <th>触发原因</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="tickets.length === 0">
            <td colspan="7" style="text-align: center; color: var(--muted, #909399)">
              {{ loading ? '正在加载咨询队列…' : '当前队列暂无待接管咨询' }}
            </td>
          </tr>
          <tr v-for="ticket in tickets" :key="ticket.id">
            <td>
              <span class="tag" :class="formatTicketPriorityTag(ticket.priority).tagClass">
                {{ formatTicketPriorityTag(ticket.priority).label }}
              </span>
            </td>
            <td><strong>#{{ ticket.id }}</strong></td>
            <td>{{ ticket.channel }}</td>
            <td>
              <span class="masked-summary">{{ ticket.maskedSummary }}</span>
            </td>
            <td>{{ ticket.waitTime }}</td>
            <td>
              <span
                class="tag"
                :class="ticket.triggerReason === 'NEGATIVE_FEEDBACK' ? 'tag--red' : 'tag--gray'"
              >
                {{ ticket.triggerReasonLabel }}
              </span>
            </td>
            <td>
              <template v-if="ticket.status === 'IN_PROGRESS'">
                <button
                  v-if="ticket.id === activeTicketId"
                  type="button"
                  class="btn btn--cta btn--sm"
                  @click="goToTakeover(ticket.id)"
                >
                  继续处理
                </button>
                <span v-else class="tag tag--gray">他人处理中</span>
              </template>
              <template v-else-if="ticket.status === 'RESOLVED'">
                <span class="tag tag--green">已办结</span>
              </template>
              <template v-else>
                <button
                  type="button"
                  class="btn btn--sm"
                  :class="formatTicketPriorityTag(ticket.priority).buttonClass"
                  :disabled="hasActiveTicket"
                  :title="hasActiveTicket ? '坐席活动工单上限 1/1，请先处理完当前工单' : '接管此会话'"
                  @click="handleTakeover(ticket)"
                >
                  接管
                </button>
              </template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 运行指标卡片（严格对照原型 3 列统计网格） -->
    <div class="stat-grid" style="grid-template-columns: repeat(3, 1fr); margin-top: 16px">
      <div class="card stat-card">
        <span class="caption">今日接管</span>
        <p class="num">{{ stats.todayTakeoverCount }}</p>
        <span class="trend trend--up">平均响应 {{ stats.avgResponseSeconds }} 秒</span>
      </div>
      <div class="card stat-card">
        <span class="caption">AI 独立解决率</span>
        <p class="num">{{ stats.aiResolutionRate }}%</p>
        <span class="trend trend--up">较上周 +1.2%</span>
      </div>
      <div class="card stat-card">
        <span class="caption">当前排队</span>
        <p class="num">{{ stats.queueLength }}</p>
        <span class="trend trend--down">高优先级 {{ stats.highPriorityCount }} 个</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.inbox-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.stat-grid {
  display: grid;
  gap: 16px;
}
.stat-card {
  display: flex;
  flex-direction: column;
}
.num {
  margin: 8px 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary, #303133);
}
.trend {
  font-size: 12px;
}
.masked-summary {
  font-size: 13px;
  line-height: 1.6;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr !important;
  }
}
</style>
