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

const router = useRouter()

const loading = ref(false)
const tickets = ref<ConsultTicket[]>([])
const activeTicketId = ref<string | null>(null)

const stats = reactive<CsStats>({
  todayTakeoverCount: 14,
  avgResponseSeconds: 42,
  aiResolutionRate: 89.4,
  queueLength: 0,
  highPriorityCount: 0,
})

const filters = reactive({
  priority: '' as TicketPriority | '',
  triggerReason: '' as TicketTriggerReason | '',
  q: '',
})

function asTicket(row: unknown): ConsultTicket {
  return row as ConsultTicket
}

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

function priorityTagType(priority: TicketPriority): 'danger' | 'warning' | 'info' {
  if (priority === 'HIGH') return 'danger'
  if (priority === 'MEDIUM') return 'warning'
  return 'info'
}

function priorityLabel(priority: TicketPriority): string {
  if (priority === 'HIGH') return '高'
  if (priority === 'MEDIUM') return '中'
  return '低'
}

const hasActiveTicket = computed(() => !!activeTicketId.value)

async function handleTakeover(ticket: ConsultTicket) {
  if (hasActiveTicket.value && activeTicketId.value !== ticket.id) {
    ElMessageBox.alert(
      `您当前已有活动工单 #${activeTicketId.value}。根据 PRD 客服运营规范，同一坐席同一时间只允许接管 1 个活动工单。请先处理或释放当前工单。`,
      '活动工单占位冲突',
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
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B14</p>
        <h1>咨询队列</h1>
        <p class="caption">
          设计骨架对照原型 inbox.html。AI 置信度低、用户点踩或主动请求人工时进入本队列，摘要严格脱敏。
        </p>
      </div>
      <div class="head-actions">
        <el-tag v-if="hasActiveTicket" type="warning" effect="dark" size="large">
          我在线 · 活动工单 1/1 (#{{ activeTicketId }})
        </el-tag>
        <el-tag v-else type="success" size="large">我在线 · 活动工单 0/1</el-tag>
      </div>
    </header>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="工单规则"
      description="每个客服同一时间只允许一个活动工单；AI 低置信度、用户点踩或主动请求人工时进入本队列，摘要已脱敏。"
    />

    <!-- 筛选工具栏 -->
    <el-card shadow="never" class="filter-card mb-16">
      <div class="filter-row">
        <div class="filter-group">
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

          <el-button size="small" @click="loadData">查询</el-button>
        </div>

        <div class="filter-actions">
          <el-button link size="small" @click="loadData">刷新队列</el-button>
        </div>
      </div>
    </el-card>

    <!-- 咨询工单表格 -->
    <el-card shadow="never" v-loading="loading">
      <el-table :data="tickets" empty-text="当前队列暂无待接管咨询" stripe>
        <el-table-column label="优先级" width="100">
          <template #default="{ row }">
            <el-tag :type="priorityTagType(asTicket(row).priority)" effect="plain" size="small">
              {{ priorityLabel(asTicket(row).priority) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="会话" width="120">
          <template #default="{ row }">
            <strong>#{{ asTicket(row).id }}</strong>
          </template>
        </el-table-column>

        <el-table-column prop="channel" label="来源" width="160" />

        <el-table-column label="脱敏摘要" min-width="280">
          <template #default="{ row }">
            <span class="masked-summary">{{ asTicket(row).maskedSummary }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="waitTime" label="等待时间" width="120" />

        <el-table-column label="触发原因" width="170">
          <template #default="{ row }">
            <el-tag
              :type="asTicket(row).triggerReason === 'NEGATIVE_FEEDBACK' ? 'danger' : 'info'"
              size="small"
            >
              {{ asTicket(row).triggerReasonLabel }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <template v-if="asTicket(row).status === 'IN_PROGRESS'">
              <el-button
                v-if="asTicket(row).id === activeTicketId"
                type="warning"
                link
                @click="goToTakeover(asTicket(row).id)"
              >
                继续处理
              </el-button>
              <el-tag v-else type="info" size="small">他人处理中</el-tag>
            </template>
            <template v-else-if="asTicket(row).status === 'RESOLVED'">
              <el-tag type="success" size="small">已办结</el-tag>
            </template>
            <template v-else>
              <el-tooltip
                v-if="hasActiveTicket"
                content="坐席活动工单上限 1/1，请先处理完当前工单"
                placement="top"
              >
                <span>
                  <el-button link type="primary" disabled>接管</el-button>
                </span>
              </el-tooltip>
              <el-button
                v-else
                link
                type="primary"
                @click="handleTakeover(asTicket(row))"
              >
                接管
              </el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 运行指标卡片 -->
    <div class="stat-grid mt-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">今日接管</span>
        <p class="num">{{ stats.todayTakeoverCount }}</p>
        <span class="trend">平均响应 {{ stats.avgResponseSeconds }} 秒</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">AI 独立解决率</span>
        <p class="num">{{ stats.aiResolutionRate }}%</p>
        <span class="trend text-success">较上周 +1.2%</span>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <span class="caption">当前排队</span>
        <p class="num">{{ stats.queueLength }}</p>
        <span class="trend">高优先级 {{ stats.highPriorityCount }} 个</span>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.cs-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: #909399;
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.filter-card {
  background: var(--el-fill-color-blank);
}
.filter-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.filter-group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.stat-card {
  display: flex;
  flex-direction: column;
}
.num {
  font-size: 24px;
  font-weight: 700;
  margin: 8px 0;
  color: var(--el-text-color-primary);
}
.trend {
  font-size: 12px;
  color: #909399;
}
.text-success {
  color: var(--el-color-success);
}
.masked-summary {
  font-size: 13px;
  color: var(--el-text-color-primary);
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
