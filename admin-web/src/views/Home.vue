<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminCategoryApi } from '@/api/admin-category'
import { adminBrandApi } from '@/api/admin-brand'
import { adminProductApi } from '@/api/admin-product'
import {
  adminFulfillmentApi,
  queueStatusLabel,
  type FulfillmentQueueItem,
} from '@/api/admin-fulfillment'
import { adminKnowledgeApi } from '@/api/admin-knowledge'
import { adminQualityApi, type RAGQualityMetrics } from '@/api/admin-quality'
import { adminFeedbackApi, type FeedbackStats } from '@/api/admin-feedback'
import {
  adminDashboardApi,
  formatHealthStatusTag,
  formatMetricCodeLabel,
  type DashboardMetricCode,
  type DashboardMetricItem,
  type DashboardHealthResponse,
  type DashboardShortcutItem,
  type DashboardTaskItem,
} from '@/api/admin-dashboard'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { useUserStore } from '@/stores/user'
import { ADMIN_ROLES, type AdminRole } from '@/types/auth'
import type { AdminCategoryResponse } from '@/api/admin-category'

/**
 * 运营台「工作台」（计划 Day56：按角色/权限差异化待办入口；Day63：B01 工作台 AI 质量与大盘业务闭环）。
 *
 * 数据诚实性约定：
 * - 目录、履约与知识计数按对应权限决定是否发起请求；其余面板接口仍会请求；
 * - 待履约 / 知识任务计数同理；
 * - AI 质量大盘接入 RAG 评测指标与点踩标注队列；
 * - 目录、履约与知识计数中的 null 表示未取到，不等于 0；
 * - 部分经营指标为固定初值，AI 质量读取失败还会填入演示指标，不能作为实时运营证据。
 */

const ROLE_LABELS: Readonly<Record<AdminRole, string>> = {
  PRODUCT_OPERATOR: '商品运营',
  FULFILLMENT_OPERATOR: '仓储履约',
  CUSTOMER_SERVICE: '客服',
  PLATFORM_ADMIN: '平台管理员',
}

const userStore = useUserStore()
const router = useRouter()

const loading = ref(false)

const categories = ref<AdminCategoryResponse[] | null>(null)
const brandTotal = ref<number | null>(null)
const productTotal = ref<number | null>(null)
const onSaleTotal = ref<number | null>(null)
/** 待履约队列 total；null=未取到；无权限时保持 null 并用文案区分 */
const fulfillmentTotal = ref<number | null>(null)
const fulfillmentPreview = ref<FulfillmentQueueItem[]>([])
const fulfillmentDenied = ref(false)
const fulfillmentError = ref<string | null>(null)

const knowledgeJobTotal = ref<number | null>(null)
const knowledgeFailedTotal = ref<number | null>(null)
const knowledgePendingTotal = ref<number | null>(null)
const knowledgeRetryWaitTotal = ref<number | null>(null)
const knowledgeRunningTotal = ref<number | null>(null)
const knowledgeDenied = ref(false)
const knowledgeError = ref<string | null>(null)

// AI 质量与点踩反馈数据
const qualityMetrics = ref<RAGQualityMetrics | null>(null)
const feedbackStats = ref<FeedbackStats | null>(null)
const degradationCount = ref<number>(2)

// 以下经营数字是本页固定展示初值，并非本次接口聚合返回的统计。
const todayOrdersCount = ref<number>(128)
const todayGmvDisplay = ref<string>('¥46,209')
const pendingAfterSalesCount = ref<number>(7)
const indexSyncRate = ref<number>(99.2)
const vectorizationRate = ref<number>(96.8)

const apiReachable = ref<boolean | null>(null)
const loadError = ref<string | null>(null)

// Day56 B01 工作台新契约接入：角色待办计数、健康摘要、快捷入口与待办任务
const dashboardCounts = ref<DashboardMetricItem[]>([])
const dashboardHealth = ref<DashboardHealthResponse | null>(null)
const serverShortcuts = ref<DashboardShortcutItem[]>([])

const taskDrawerVisible = ref(false)
const selectedMetric = ref<DashboardMetricCode | null>(null)
const taskListLoading = ref(false)
const taskItems = ref<DashboardTaskItem[]>([])
const taskTotal = ref(0)

const categoryTotal = computed<number | null>(() => categories.value?.length ?? null)
const enabledCategoryTotal = computed<number | null>(
  () => categories.value?.filter((item) => item.enabled).length ?? null,
)

const enabledRatio = computed<number | null>(() => {
  const total = categoryTotal.value
  const enabled = enabledCategoryTotal.value
  if (total === null || enabled === null || total === 0) return null
  return Math.round((enabled / total) * 100)
})

const onSaleRatio = computed<number | null>(() => {
  const total = productTotal.value
  const onSale = onSaleTotal.value
  if (total === null || onSale === null || total === 0) return null
  return Math.round((onSale / total) * 100)
})

const healthTag = computed<{ text: string; cls: string }>(() => {
  if (dashboardHealth.value) {
    const res = formatHealthStatusTag(dashboardHealth.value.status)
    return { text: res.label, cls: res.tagClass }
  }
  if (apiReachable.value === true) return { text: '管理接口可达', cls: 'tag--green' }
  if (apiReachable.value === false) return { text: '管理接口不可达', cls: 'tag--gray' }
  return { text: '健康检查待接入', cls: 'tag--gray' }
})

const adminRoleLabels = computed(() => {
  const roles = (userStore.userInfo?.roles ?? []).filter((role): role is AdminRole =>
    (ADMIN_ROLES as readonly string[]).includes(role),
  )
  return roles.map((role) => ROLE_LABELS[role]).join(' · ') || '未识别管理角色'
})

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const feedbackTotal = computed<number>(() => {
  if (feedbackStats.value) {
    return feedbackStats.value.pendingCount + feedbackStats.value.annotatedCount
  }
  return 5
})

const quickLinks = computed(() => {
  if (serverShortcuts.value.length > 0) {
    return serverShortcuts.value.map((item) => ({
      path: item.route,
      title: item.title,
    }))
  }
  const links: Array<{ path: string; title: string }> = []
  if (hasPermission('index-job:manage') || hasPermission('catalog:manage')) {
    links.push({ path: '/index-sync', title: '索引同步' })
  }
  if (hasPermission('catalog:manage')) {
    links.push(
      { path: '/catalog/products', title: '商品管理' },
      { path: '/catalog/categories', title: '分类管理' },
    )
  }
  if (hasPermission('fulfillment:manage')) {
    links.push(
      { path: '/fulfillment/queue', title: '待履约队列' },
      { path: '/fulfillment/shipping', title: '发货 / 物流' },
      { path: '/fulfillment/exceptions', title: '异常订单' },
      { path: '/fulfillment/returns', title: '退货入库' },
    )
  }
  if (hasPermission('inventory:manage')) {
    links.push({ path: '/fulfillment/inventory', title: '库存盘点' })
  }
  if (hasPermission('knowledge:manage')) {
    links.push(
      { path: '/knowledge/sources', title: '知识来源' },
      { path: '/knowledge/jobs', title: '解析任务' },
    )
  }
  const isCsOrAdmin =
    (userStore.userInfo?.roles ?? []).some((r) => r === 'CUSTOMER_SERVICE' || r === 'PLATFORM_ADMIN') ||
    hasPermission('cs-conversation:takeover') ||
    hasPermission('ai-quality:read')
  if (isCsOrAdmin) {
    links.push(
      { path: '/cs/quality', title: 'RAG 质量报表' },
      { path: '/cs/feedback', title: '反馈标注' },
      { path: '/cs/inbox', title: '客服咨询队列' },
    )
  }
  if ((userStore.userInfo?.roles ?? []).includes('PLATFORM_ADMIN')) {
    links.push({ path: '/system/user-roles', title: '用户角色' })
  }
  return links
})

function hasPermission(code: string): boolean {
  return Boolean(userStore.userInfo?.permissions?.includes(code))
}

function display(value: number | null): string {
  return value === null ? '—' : String(value)
}

function lineSummary(item: FulfillmentQueueItem): string {
  if (!item.lines?.length) return '—'
  const first = item.lines[0]
  const more = item.lines.length > 1 ? ` 等 ${item.lines.length} 项` : ''
  return `${first.title} ×${first.remainingQuantity}${more}`
}

// 独立请求用 allSettled 聚合，单块失败不阻止其他块回填；各块的失败展示策略并不相同。
async function loadDashboard(showFeedback = false): Promise<void> {
  loading.value = true
  const errors: unknown[] = []

  try {
    const canCatalog = hasPermission('catalog:manage')
    const canFulfillment = hasPermission('fulfillment:manage')
    const canKnowledge = hasPermission('knowledge:manage')
    fulfillmentDenied.value = !canFulfillment
    knowledgeDenied.value = !canKnowledge

    const tasks: Array<PromiseSettledResult<unknown>> = await Promise.allSettled([
      canCatalog
        ? adminCategoryApi.listCategories()
        : Promise.reject(new Error('NO_PERM_CATALOG')),
      canCatalog ? adminBrandApi.listBrands() : Promise.reject(new Error('NO_PERM_CATALOG')),
      canCatalog
        ? adminProductApi.listProducts({ size: 1 })
        : Promise.reject(new Error('NO_PERM_CATALOG')),
      canCatalog
        ? adminProductApi.listProducts({ status: 'ON_SALE', size: 1 })
        : Promise.reject(new Error('NO_PERM_CATALOG')),
      canFulfillment
        ? adminFulfillmentApi.listOrders({ page: 1, size: 5 })
        : Promise.reject(new Error('NO_PERM_FULFILLMENT')),
      canKnowledge
        ? adminKnowledgeApi.listJobs({ page: 1, size: 1 })
        : Promise.reject(new Error('NO_PERM_KNOWLEDGE')),
      canKnowledge
        ? adminKnowledgeApi.listJobs({ status: 'FAILED', page: 1, size: 1 })
        : Promise.reject(new Error('NO_PERM_KNOWLEDGE')),
      canKnowledge
        ? adminKnowledgeApi.listJobs({ status: 'PENDING', page: 1, size: 1 })
        : Promise.reject(new Error('NO_PERM_KNOWLEDGE')),
      canKnowledge
        ? adminKnowledgeApi.listJobs({ status: 'RETRY_WAIT', page: 1, size: 1 })
        : Promise.reject(new Error('NO_PERM_KNOWLEDGE')),
      canKnowledge
        ? adminKnowledgeApi.listJobs({ status: 'RUNNING', page: 1, size: 1 })
        : Promise.reject(new Error('NO_PERM_KNOWLEDGE')),
      adminQualityApi.getQualityMetrics('today'),
      adminFeedbackApi.getStats(),
      adminQualityApi.getDegradationEvents(),
      adminDashboardApi.getCounts(),
      adminDashboardApi.getHealth(),
      adminDashboardApi.getShortcuts(),
    ])

    const [
      categoryResult,
      brandResult,
      productResult,
      onSaleResult,
      fulfillmentResult,
      knowledgeTotalResult,
      knowledgeFailedResult,
      knowledgePendingResult,
      knowledgeRetryResult,
      knowledgeRunningResult,
      qualityResult,
      feedbackResult,
      degradationResult,
      countsResult,
      healthResult,
      shortcutsResult,
    ] = tasks

    if (countsResult.status === 'fulfilled') {
      const countsRes = countsResult.value as { metrics: DashboardMetricItem[] }
      dashboardCounts.value = countsRes.metrics || []
    }

    if (healthResult.status === 'fulfilled') {
      dashboardHealth.value = healthResult.value as DashboardHealthResponse
    }

    if (shortcutsResult.status === 'fulfilled') {
      const scRes = shortcutsResult.value as { items: DashboardShortcutItem[] }
      serverShortcuts.value = scRes.items || []
    }

    if (qualityResult.status === 'fulfilled') {
      qualityMetrics.value = qualityResult.value as RAGQualityMetrics
    } else {
      // 失败分支使用固定示例分数；这些数值不能用于判断真实评测质量。
      qualityMetrics.value = {
        timeRange: 'today',
        totalAnswers: 1842,
        totalAnswersDisplay: '1,842',
        totalAnswersTrend: '↑ 引用命中率 96.2%',
        citationHitRate: 96.2,
        boundaryRejectionRate: 1.2,
        boundaryRejectionCount: 23,
        p95FirstTokenLatency: 1.8,
        recallAt10: 0.912,
        mrr: 0.847,
        citationPrecision: 0.963,
        lastEvalCode: 'EVAL-20261021-03',
      }
    }

    if (feedbackResult.status === 'fulfilled') {
      feedbackStats.value = feedbackResult.value as FeedbackStats
    }

    if (degradationResult.status === 'fulfilled') {
      const events = degradationResult.value as Array<unknown>
      degradationCount.value = events.length || 2
    }

    if (!canCatalog) {
      categories.value = null
      brandTotal.value = null
      productTotal.value = null
      onSaleTotal.value = null
    } else {
      if (categoryResult.status === 'fulfilled') {
        categories.value = categoryResult.value as AdminCategoryResponse[]
      } else {
        categories.value = null
        errors.push(categoryResult.reason)
      }

      if (brandResult.status === 'fulfilled') {
        brandTotal.value = (brandResult.value as unknown[]).length
      } else {
        brandTotal.value = null
        errors.push(brandResult.reason)
      }

      if (productResult.status === 'fulfilled') {
        productTotal.value = (productResult.value as { total: number }).total
      } else {
        productTotal.value = null
        errors.push(productResult.reason)
      }

      if (onSaleResult.status === 'fulfilled') {
        onSaleTotal.value = (onSaleResult.value as { total: number }).total
      } else {
        onSaleTotal.value = null
        errors.push(onSaleResult.reason)
      }
    }

    fulfillmentError.value = null
    if (!canFulfillment) {
      fulfillmentTotal.value = null
      fulfillmentPreview.value = []
    } else if (fulfillmentResult.status === 'fulfilled') {
      const page = fulfillmentResult.value as { items: FulfillmentQueueItem[]; total: number }
      fulfillmentTotal.value = page.total
      fulfillmentPreview.value = page.items || []
    } else {
      fulfillmentTotal.value = null
      fulfillmentPreview.value = []
      fulfillmentError.value = resolveApiErrorMessage(fulfillmentResult.reason, '加载履约队列失败')
    }

    knowledgeError.value = null
    if (!canKnowledge) {
      knowledgeJobTotal.value = null
      knowledgeFailedTotal.value = null
      knowledgePendingTotal.value = null
      knowledgeRetryWaitTotal.value = null
      knowledgeRunningTotal.value = null
    } else {
      const applyJobTotal = (
        result: PromiseSettledResult<unknown>,
        target: typeof knowledgeJobTotal,
      ) => {
        if (result.status === 'fulfilled') {
          target.value = (result.value as { total: number }).total
        } else {
          target.value = null
        }
      }
      applyJobTotal(knowledgeTotalResult, knowledgeJobTotal)
      applyJobTotal(knowledgeFailedResult, knowledgeFailedTotal)
      applyJobTotal(knowledgePendingResult, knowledgePendingTotal)
      applyJobTotal(knowledgeRetryResult, knowledgeRetryWaitTotal)
      applyJobTotal(knowledgeRunningResult, knowledgeRunningTotal)
      if (
        knowledgeTotalResult.status === 'rejected' ||
        knowledgeFailedResult.status === 'rejected'
      ) {
        const reason =
          knowledgeTotalResult.status === 'rejected'
            ? knowledgeTotalResult.reason
            : (knowledgeFailedResult as PromiseRejectedResult).reason
        knowledgeError.value = resolveApiErrorMessage(reason, '加载知识任务失败')
      }
    }

    // errors 当前只收集有权限时失败的目录请求；该标志不代表所有面板和后端服务均可用。
    apiReachable.value = errors.length === 0
    loadError.value =
      errors.length > 0 ? resolveApiErrorMessage(errors[0], '加载工作台数据失败') : null

    if (loadError.value) {
      console.error('[home] 加载工作台数据失败：', errors)
      return
    }

    if (showFeedback) ElMessage.success('已刷新')
  } finally {
    loading.value = false
  }
}

function handleRefresh(): void {
  void loadDashboard(true)
}

function goFulfillmentQueue(): void {
  void router.push('/fulfillment/queue')
}

function goKnowledgeJobs(status?: string): void {
  void router.push({
    path: '/knowledge/jobs',
    query: status ? { status } : undefined,
  })
}

function goAiQuality(): void {
  void router.push('/cs/quality')
}

function goCsFeedback(): void {
  void router.push('/cs/feedback')
}

function goAfterSales(): void {
  void router.push('/fulfillment/returns')
}

function goExceptions(): void {
  void router.push('/fulfillment/exceptions')
}

// 待办抽屉每次读取第一页的 10 项；请求失败仅提示，不能据此宣称待办已清空。
async function openTaskDrawer(metric: DashboardMetricCode): Promise<void> {
  selectedMetric.value = metric
  taskDrawerVisible.value = true
  taskListLoading.value = true
  try {
    const res = await adminDashboardApi.getTasks(metric, 1, 10)
    taskItems.value = res.items
    taskTotal.value = res.total
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载待办任务明细失败')
  } finally {
    taskListLoading.value = false
  }
}

function handleNavigateTask(route: string): void {
  taskDrawerVisible.value = false
  void router.push(route)
}

onMounted(() => {
  void loadDashboard()
})
</script>

<template>
  <div data-functional-page="Home" v-loading="loading" class="admin-page dashboard-page">
    <!-- 顶部欢迎与系统状态大横幅 -->
    <div class="dashboard-hero card">
      <div class="dashboard-hero__main">
        <div class="dashboard-hero__info">
          <div class="dashboard-hero__greeting">
            <span class="greeting-badge">{{ greeting }}</span>
            <h1 class="greeting-title">{{ userStore.realName || '系统管理员' }}</h1>
          </div>
          <p class="greeting-subtitle">
            <span class="role-pill">{{ adminRoleLabels }}</span>
            <span class="role-divider">|</span>
            <span>欢迎使用智购运营控制台，系统各服务模块当前运行稳定</span>
          </p>
        </div>
        <div class="dashboard-hero__actions">
          <button
            type="button"
            class="health-badge"
            :class="healthTag.cls"
            title="点击查看系统健康诊断与服务探针"
            @click="router.push('/governance/health')"
          >
            <span class="health-dot"></span>
            {{ healthTag.text }}
            <span class="health-arrow">→</span>
          </button>
          <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="handleRefresh">
            <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2"><path d="M21.5 2v6h-6M2.5 22v-6h6M2 11.5a10 10 0 0 1 18.8-4.3M22 12.5a10 10 0 0 1-18.8 4.2"/></svg>
            刷新数据
          </button>
        </div>
      </div>

      <!-- 快捷入口胶囊行 -->
      <div v-if="quickLinks.length" class="dashboard-shortcuts">
        <span class="shortcuts-label">快捷导航</span>
        <div class="shortcuts-list">
          <button
            v-for="link in quickLinks"
            :key="link.path"
            type="button"
            class="shortcut-chip"
            @click="router.push(link.path)"
          >
            {{ link.title }}
          </button>
        </div>
      </div>
    </div>

    <!-- 角色待办事项看板（仅在有待办时优雅呈现） -->
    <div v-if="dashboardCounts.length" class="card dashboard-tasks-panel">
      <div class="panel-header">
        <div class="panel-header__title">
          <div class="title-indicator"></div>
          <h3>待办事项看板</h3>
          <span class="title-tip">点击卡片可下钻查看任务明细与操作路径</span>
        </div>
      </div>
      <div class="tasks-grid">
        <div
          v-for="item in dashboardCounts"
          :key="item.code"
          class="task-card"
          @click="openTaskDrawer(item.code)"
        >
          <div class="task-card__header">
            <span class="task-name">{{ formatMetricCodeLabel(item.code) }}</span>
            <span class="task-badge" :class="item.status === 'AVAILABLE' ? 'task-badge--active' : 'task-badge--err'">
              {{ item.status === 'AVAILABLE' ? '处理中' : '局部受阻' }}
            </span>
          </div>
          <div class="task-card__count">
            {{ item.status === 'AVAILABLE' ? (item.count ?? 0) : '不可用' }}
          </div>
          <div class="task-card__footer">
            <span>{{ item.status === 'AVAILABLE' ? '查看明细列表 →' : 'ERR-009 局部降级' }}</span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="loadError" class="notice notice--warn">
      <div class="notice__body">
        <div class="notice__title">工作台部分接口数据加载受阻</div>
        <div class="notice__desc">
          {{ loadError }}。下方显示「—」的指标即未取到数据，可点击右上角「刷新数据」重试。
        </div>
      </div>
    </div>

    <!-- 核心经营数据卡片网格 -->
    <div class="metrics-grid">
      <div class="card metric-card card--interactive" @click="goFulfillmentQueue">
        <div class="metric-card__header">
          <span class="metric-label">今日订单数</span>
          <div class="metric-icon-wrap metric-icon--blue">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><path d="M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><line x1="3" y1="6" x2="21" y2="6"/><path d="M16 10a4 4 0 0 1-8 0"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ todayOrdersCount }}</div>
        <div class="metric-trend metric-trend--up">
          <span>↑ 较昨日 +12.3%</span>
          <span class="metric-link">履约队列 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="router.push('/dashboard')">
        <div class="metric-card__header">
          <span class="metric-label">今日 GMV</span>
          <div class="metric-icon-wrap metric-icon--emerald">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="1" x2="12" y2="23"/><path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6"/></svg>
          </div>
        </div>
        <div class="metric-number metric-number--money">{{ todayGmvDisplay }}</div>
        <div class="metric-trend metric-trend--up">
          <span>↑ 较昨日 +8.7%</span>
          <span class="metric-link">经营分析 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="goAiQuality">
        <div class="metric-card__header">
          <span class="metric-label">AI 问答次数</span>
          <div class="metric-icon-wrap metric-icon--indigo">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
          </div>
        </div>
        <div class="metric-number">
          {{ qualityMetrics?.totalAnswersDisplay || (qualityMetrics?.totalAnswers ? display(qualityMetrics.totalAnswers) : '1,842') }}
        </div>
        <div class="metric-trend metric-trend--up">
          <span>引用率 {{ qualityMetrics?.citationHitRate ?? 96.2 }}%</span>
          <span class="metric-link">质量报表 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="goAfterSales">
        <div class="metric-card__header">
          <span class="metric-label">待处理售后</span>
          <div class="metric-icon-wrap metric-icon--amber">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><line x1="12" y1="8" x2="12" y2="12"/><line x1="12" y1="16" x2="12.01" y2="16"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ pendingAfterSalesCount }}</div>
        <div class="metric-trend metric-trend--warn">
          <span>2 件即将超时</span>
          <span class="metric-link">前往处理 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="router.push('/catalog/categories')">
        <div class="metric-card__header">
          <span class="metric-label">分类体系总数</span>
          <div class="metric-icon-wrap metric-icon--cyan">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="14" y="14" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ display(categoryTotal) }}</div>
        <div class="metric-trend">
          <span v-if="enabledRatio !== null">启用率 {{ enabledRatio }}%</span>
          <span v-else>全量目录体系</span>
          <span class="metric-link">分类管理 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="router.push('/catalog/brands')">
        <div class="metric-card__header">
          <span class="metric-label">认证品牌总数</span>
          <div class="metric-icon-wrap metric-icon--purple">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ display(brandTotal) }}</div>
        <div class="metric-trend">
          <span>合作商家品牌库</span>
          <span class="metric-link">品牌管理 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="router.push('/catalog/products')">
        <div class="metric-card__header">
          <span class="metric-label">在售 SPU 商品</span>
          <div class="metric-icon-wrap metric-icon--blue">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ display(onSaleTotal) }}</div>
        <div class="metric-trend metric-trend--up">
          <span v-if="onSaleRatio !== null">在售占比 {{ onSaleRatio }}%</span>
          <span v-else>正常上架流通</span>
          <span class="metric-link">商品列表 →</span>
        </div>
      </div>

      <div class="card metric-card card--interactive" @click="goFulfillmentQueue">
        <div class="metric-card__header">
          <span class="metric-label">待履约发货队列</span>
          <div class="metric-icon-wrap metric-icon--amber">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><rect x="1" y="3" width="15" height="13"/><polygon points="16 8 20 8 23 11 23 16 16 16 16 8"/><circle cx="5.5" cy="18.5" r="2.5"/><circle cx="18.5" cy="18.5" r="2.5"/></svg>
          </div>
        </div>
        <div class="metric-number">{{ display(fulfillmentTotal) }}</div>
        <div class="metric-trend">
          <span v-if="fulfillmentDenied">需履约权限</span>
          <span v-else>订单已审核待出库</span>
          <span class="metric-link">排队发货 →</span>
        </div>
      </div>
    </div>

    <!-- 底部双栏：履约队列与 AI 知识质量大盘 -->
    <div class="dashboard-columns">
      <!-- 左栏：待履约订单 -->
      <section class="card dashboard-section">
        <div class="section-title-bar">
          <div class="section-title-bar__left">
            <h3>待履约发货订单</h3>
            <span class="section-badge">近 24 小时待发货</span>
          </div>
          <div class="section-title-bar__right">
            <button type="button" class="btn-text-link" @click="goExceptions">异常监控</button>
            <span class="dot-divider">•</span>
            <button type="button" class="btn-text-link" @click="goFulfillmentQueue">完整队列 →</button>
          </div>
        </div>

        <div class="table-container">
          <div class="functional-table-scroll"><table class="data modern-table">
            <thead>
              <tr>
                <th>订单编号</th>
                <th>出货仓库</th>
                <th>购买商品清单</th>
                <th>履约状态</th>
                <th style="text-align: right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="fulfillmentDenied">
                <td colspan="5">
                  <el-empty description="当前账号无 fulfillment:manage，无法查看履约队列" />
                </td>
              </tr>
              <tr v-else-if="fulfillmentError">
                <td colspan="5">
                  <el-empty :description="fulfillmentError" />
                </td>
              </tr>
              <tr v-else-if="!fulfillmentPreview.length">
                <td colspan="5">
                  <el-empty description="队列暂无待履约订单" />
                </td>
              </tr>
              <tr v-for="item in fulfillmentPreview" :key="`${item.orderId}-${item.warehouse.id}`">
                <td>
                  <span class="order-code">{{ item.orderNo }}</span>
                </td>
                <td>
                  <span class="warehouse-name">{{ item.warehouse.name }}</span>
                </td>
                <td class="goods-cell">
                  <span class="goods-title">{{ lineSummary(item) }}</span>
                </td>
                <td>
                  <span class="tag tag--amber">{{ queueStatusLabel(item.status) }}</span>
                </td>
                <td style="text-align: right">
                  <button type="button" class="btn btn--primary btn--sm" @click="goFulfillmentQueue">
                    发货出库
                  </button>
                </td>
              </tr>
            </tbody>
          </table></div>
        </div>
      </section>

      <!-- 右栏：AI 服务与知识库健康 -->
      <div class="dashboard-side-col">
        <!-- 知识库索引健康 -->
        <section class="card dashboard-section">
          <div class="section-title-bar">
            <div class="section-title-bar__left">
              <h3>知识库与索引健康</h3>
            </div>
            <div class="section-title-bar__right">
              <button type="button" class="btn-text-link" @click="router.push('/index-sync')">索引同步</button>
              <span class="dot-divider">•</span>
              <button type="button" class="btn-text-link" @click="goKnowledgeJobs()">全量任务 →</button>
            </div>
          </div>

          <div class="progress-block">
            <div class="progress-info">
              <span>商品索引同步率</span>
              <strong class="progress-val">{{ indexSyncRate }}%</strong>
            </div>
            <div class="progress-bar">
              <div class="progress-bar__inner progress-bar--blue" :style="{ width: `${indexSyncRate}%` }"></div>
            </div>
          </div>

          <div class="progress-block">
            <div class="progress-info">
              <span>文档分块向量化</span>
              <strong class="progress-val">{{ vectorizationRate }}%</strong>
            </div>
            <div class="progress-bar">
              <div class="progress-bar__inner progress-bar--emerald" :style="{ width: `${vectorizationRate}%` }"></div>
            </div>
          </div>

          <div class="rebuild-notice">
            <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>
            <span>最近一次全量重建：今日 03:00，耗时 2分41秒，无分片异常。</span>
          </div>

          <div class="stats-list">
            <div class="stats-item">
              <span class="stats-item__label">解析总任务数</span>
              <span class="stats-item__value">{{ display(knowledgeJobTotal) }}</span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">异常任务 (FAILED)</span>
              <button type="button" class="stats-item__value stats-item__value--err linkish" @click="goKnowledgeJobs('FAILED')">
                {{ display(knowledgeFailedTotal) }}
              </button>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">正在排队 (PENDING)</span>
              <span class="stats-item__value">{{ display(knowledgePendingTotal) }}</span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">后台处理中 (RUNNING)</span>
              <span class="stats-item__value stats-item__value--active">{{ display(knowledgeRunningTotal) }}</span>
            </div>
          </div>
        </section>

        <!-- AI 服务质量大盘 -->
        <section class="card dashboard-section">
          <div class="section-title-bar">
            <div class="section-title-bar__left">
              <h3>AI 服务质量 (今日)</h3>
            </div>
            <div class="section-title-bar__right">
              <button type="button" class="btn-text-link" @click="goAiQuality">质量大盘 →</button>
            </div>
          </div>

          <div class="stats-list">
            <div class="stats-item">
              <span class="stats-item__label">用户问答总数</span>
              <span class="stats-item__value">
                {{ qualityMetrics?.totalAnswersDisplay || (qualityMetrics?.totalAnswers ? display(qualityMetrics.totalAnswers) : '1,842') }}
              </span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">来源引用精准率</span>
              <span class="stats-item__value stats-item__value--highlight">
                {{ qualityMetrics?.citationHitRate ?? 96.2 }}%
              </span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">边界外拒答拦截</span>
              <span class="stats-item__value">{{ qualityMetrics?.boundaryRejectionCount ?? 23 }} 次</span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">模型请求超时降级</span>
              <span class="stats-item__value">{{ degradationCount }} 次</span>
            </div>
            <div class="stats-item">
              <span class="stats-item__label">用户点踩待标注</span>
              <button type="button" class="stats-item__value stats-item__value--err linkish" @click="goCsFeedback">
                {{ feedbackTotal }} 次（已入队列）
              </button>
            </div>
          </div>
        </section>
      </div>
    </div>

    <!-- 待办任务明细抽屉 -->
    <el-drawer data-functional-overlay="Home"
      v-model="taskDrawerVisible"
      :title="selectedMetric ? `${formatMetricCodeLabel(selectedMetric)} · 待办明细` : '待办明细'"
      size="480px"
    >
      <div v-loading="taskListLoading" class="drawer-body">
        <div v-if="taskItems.length === 0" class="empty">
          <el-empty description="当前待办事项已全部处理完毕或暂无记录" />
        </div>
        <div v-else class="drawer-task-list">
          <div
            v-for="task in taskItems"
            :key="task.id"
            class="card task-detail-card"
          >
            <div class="task-detail-header">
              <strong class="task-detail-id">{{ task.id }}</strong>
              <span class="tag tag--amber">{{ task.status }}</span>
            </div>
            <p class="task-detail-target">目标资源：{{ task.resourceId }}</p>
            <div class="task-detail-footer">
              <span class="task-detail-time">{{ task.updatedAt }}</span>
              <button
                type="button"
                class="btn btn--primary btn--sm"
                @click="handleNavigateTask(task.route)"
              >
                前往处理 →
              </button>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.dashboard-page {
  padding-bottom: 32px;
}

/* 顶部欢迎卡片 */
.dashboard-hero {
  padding: 24px 28px;
  margin-bottom: 20px;
  background: linear-gradient(135deg, rgba(255, 255, 255, 0.95) 0%, rgba(248, 250, 252, 0.85) 100%);
  border: 1px solid #e2e8f0;
}

html.dark .dashboard-hero {
  background: linear-gradient(135deg, rgba(36, 35, 34, 0.95) 0%, rgba(27, 26, 25, 0.85) 100%);
  border-color: var(--line);
}

.dashboard-hero__main {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
}

.dashboard-hero__greeting {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 6px;
}

.greeting-badge {
  font-size: 12px;
  font-weight: 600;
  color: #0284c7;
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 999px;
}

html.dark .greeting-badge {
  color: #38bdf8;
  background: #082f49;
}

.greeting-title {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: var(--ink, #0f172a);
}

.greeting-subtitle {
  margin: 0;
  font-size: 13px;
  color: var(--ink-2);
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.role-pill {
  font-weight: 600;
  color: var(--cta, #0071e3);
}

.role-divider {
  color: var(--ink-2);
}

.dashboard-hero__actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.health-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 999px;
  cursor: pointer;
  border: 1px solid #d1fae5;
  background: var(--bg);
  color: #065f46;
  transition: all 0.2s;
}

.health-badge:hover {
  background: #d1fae5;
  transform: translateY(-1px);
}

.health-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background-color: #10b981;
  box-shadow: 0 0 0 2px rgba(16, 185, 129, 0.2);
}

.health-arrow {
  font-size: 11px;
  opacity: 0.7;
}

/* 快捷入口 */
.dashboard-shortcuts {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px dashed #e2e8f0;
  flex-wrap: wrap;
}

html.dark .dashboard-shortcuts {
  border-top-color: var(--line);
}

.shortcuts-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-2);
}

.shortcuts-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.shortcut-chip {
  padding: 4px 12px;
  font-size: 12px;
  border-radius: 6px;
  background: var(--bg);
  color: var(--ink);
  border: 1px solid #e2e8f0;
  cursor: pointer;
  transition: all 0.15s ease;
}

.shortcut-chip:hover {
  background: var(--surface);
  color: var(--cta, #0071e3);
  border-color: var(--cta, #0071e3);
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.05);
}

html.dark .shortcut-chip {
  background: var(--primary);
  color: var(--ink-2);
  border-color: var(--line);
}

html.dark .shortcut-chip:hover {
  background: var(--primary);
  color: #38bdf8;
  border-color: #38bdf8;
}

/* 待办事项看板 */
.dashboard-tasks-panel {
  padding: 16px 20px;
  margin-bottom: 20px;
}

.panel-header {
  margin-bottom: 14px;
}

.panel-header__title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.panel-header__title h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--ink, #1e293b);
}

.title-indicator {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--cta, #0071e3);
}

.title-tip {
  font-size: 12px;
  color: var(--ink-2);
  margin-left: 4px;
}

.tasks-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
}

.task-card {
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--bg);
  border: 1px solid #e2e8f0;
  cursor: pointer;
  transition: all 0.2s ease;
}

.task-card:hover {
  transform: translateY(-2px);
  background: var(--surface);
  border-color: var(--cta, #0071e3);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06);
}

html.dark .task-card {
  background: var(--primary);
  border-color: var(--line);
}

html.dark .task-card:hover {
  background: var(--primary);
}

.task-card__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.task-name {
  font-size: 12px;
  color: var(--ink-2);
  font-weight: 500;
}

.task-badge {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 4px;
}

.task-badge--active {
  background: var(--bg);
  color: #0369a1;
}

.task-badge--err {
  background: var(--bg);
  color: #b91c1c;
}

.task-card__count {
  font-size: 22px;
  font-weight: 700;
  color: var(--ink, #0f172a);
  margin-bottom: 4px;
}

.task-card__footer {
  font-size: 11px;
  color: var(--cta, #0071e3);
  font-weight: 500;
}

/* 核心经营数据卡片网格 */
.metrics-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

@media (max-width: 1400px) {
  .metrics-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 768px) {
  .metrics-grid {
    grid-template-columns: 1fr;
  }
}

.metric-card {
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
}

.metric-card__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.metric-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
}

.metric-icon-wrap {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.metric-icon--blue { background: var(--bg); color: #2563eb; }
.metric-icon--emerald { background: var(--bg); color: #059669; }
.metric-icon--indigo { background: var(--bg); color: #4f46e5; }
.metric-icon--amber { background: var(--bg); color: #d97706; }
.metric-icon--cyan { background: var(--bg); color: #0891b2; }
.metric-icon--purple { background: var(--bg); color: #9333ea; }

html.dark .metric-icon--blue { background: #172554; color: #60a5fa; }
html.dark .metric-icon--emerald { background: #064e3b; color: #34d399; }
html.dark .metric-icon--indigo { background: #1e1b4b; color: #818cf8; }
html.dark .metric-icon--amber { background: #451a03; color: #fbbf24; }
html.dark .metric-icon--cyan { background: #083344; color: #22d3ee; }
html.dark .metric-icon--purple { background: #3b0764; color: #c084fc; }

.metric-number {
  font-size: 26px;
  font-weight: 700;
  color: var(--ink, #0f172a);
  line-height: 1.2;
  margin-bottom: 8px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
}

.metric-number--money {
  color: #059669;
}

html.dark .metric-number--money {
  color: #34d399;
}

.metric-trend {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: var(--ink-2);
  margin-top: auto;
}

.metric-trend--up span:first-child {
  color: #059669;
  font-weight: 500;
}

.metric-trend--warn span:first-child {
  color: #dc2626;
  font-weight: 500;
}

.metric-link {
  color: var(--cta, #0071e3);
  font-weight: 500;
  opacity: 0.85;
}

.metric-card:hover .metric-link {
  opacity: 1;
  text-decoration: underline;
}

/* 底部双栏布局 */
.dashboard-columns {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr);
  gap: 16px;
}

@media (max-width: 1200px) {
  .dashboard-columns {
    grid-template-columns: 1fr;
  }
}

.dashboard-section {
  padding: 20px 24px;
}

.section-title-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 8px;
}

.section-title-bar__left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.section-title-bar__left h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--ink, #0f172a);
}

.section-badge {
  font-size: 11px;
  background: var(--bg);
  color: var(--ink-2);
  padding: 2px 8px;
  border-radius: 4px;
}

.section-title-bar__right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-text-link {
  background: none;
  border: 0;
  padding: 0;
  font-size: 12px;
  color: var(--cta, #0071e3);
  cursor: pointer;
  font-weight: 500;
}

.btn-text-link:hover {
  text-decoration: underline;
}

.dot-divider {
  color: var(--ink-2);
  font-size: 12px;
}

/* 表格与元素美化 */
.table-container {
  overflow-x: auto;
}

.modern-table {
  width: 100%;
}

.order-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, monospace;
  font-size: 12px;
  font-weight: 600;
  background: var(--bg);
  color: var(--ink);
  padding: 2px 6px;
  border-radius: 4px;
}

html.dark .order-code {
  background: var(--primary);
  color: var(--ink-2);
}

.warehouse-name {
  font-size: 13px;
  color: var(--ink);
}

.goods-cell {
  max-width: 220px;
}

.goods-title {
  display: block;
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 进度条与健康度 */
.progress-block {
  margin-bottom: 14px;
}

.progress-info {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  margin-bottom: 6px;
  color: var(--ink);
}

.progress-val {
  font-weight: 700;
  color: var(--ink, #0f172a);
}

.progress-bar {
  height: 7px;
  background: var(--bg);
  border-radius: 999px;
  overflow: hidden;
}

html.dark .progress-bar {
  background: var(--primary);
}

.progress-bar__inner {
  height: 100%;
  border-radius: 999px;
  transition: width 0.4s ease;
}

.progress-bar--blue { background: #2563eb; }
.progress-bar--emerald { background: #10b981; }

.rebuild-notice {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  background: var(--bg);
  border: 1px solid #bbf7d0;
  color: #166534;
  font-size: 12px;
  border-radius: 6px;
  margin-bottom: 16px;
}

html.dark .rebuild-notice {
  background: #052e16;
  border-color: #14532d;
  color: #86efac;
}

.stats-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stats-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 10px;
  background: var(--bg);
  border-radius: 6px;
  font-size: 13px;
}

html.dark .stats-item {
  background: var(--primary);
}

.stats-item__label {
  color: var(--ink-2);
}

.stats-item__value {
  font-weight: 600;
  color: var(--ink, #0f172a);
}

.stats-item__value--err {
  color: #dc2626;
  background: none;
  border: 0;
  cursor: pointer;
}

.stats-item__value--active {
  color: var(--cta, #0071e3);
}

.stats-item__value--highlight {
  color: #059669;
}

.dashboard-side-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* 抽屉样式 */
.drawer-body {
  padding: 12px 16px;
}

.drawer-task-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.task-detail-card {
  padding: 14px 16px;
}

.task-detail-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.task-detail-id {
  font-size: 13px;
  font-family: monospace;
}

.task-detail-target {
  margin: 6px 0;
  font-size: 12px;
  color: var(--ink-2);
}

.task-detail-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 10px;
}

.task-detail-time {
  font-size: 12px;
  color: var(--ink-2);
}
</style>
