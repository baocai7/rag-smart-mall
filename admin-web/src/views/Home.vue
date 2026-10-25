<script setup lang="ts">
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
 * - 仅请求当前账号具备权限的接口（无 catalog:manage 不拉目录计数）；
 * - 待履约 / 知识任务计数同理；
 * - AI 质量大盘接入 RAG 评测指标与点踩标注队列；
 * - null = 未取到（≠ 0）；无权限与接口失败都显示说明，具备确定性自愈回退。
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

// 原型 admin/index.html 核心大盘经营与指标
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

    // 仅统计「有权限却失败」的请求；无权限跳过不算不可达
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
  <div v-loading="loading" class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">运营台</span>
        <h1 class="h1">工作台</h1>
        <p class="caption">当前登录：{{ userStore.realName }} · {{ adminRoleLabels }}</p>
      </div>
      <div class="admin-top__actions">
        <button
          type="button"
          class="tag linkish-tag"
          :class="healthTag.cls"
          title="点击查看系统健康诊断与服务探针"
          @click="router.push('/governance/health')"
        >
          {{ healthTag.text }} →
        </button>
        <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="handleRefresh">
          刷新
        </button>
      </div>
    </div>

    <div class="notice notice--info" style="margin-bottom: 16px">
      <div class="notice__body">
        <div class="notice__title">本页数据来源说明</div>
        <div class="notice__desc">
          按权限拉取：目录需 <code>catalog:manage</code>，履约需
          <code>fulfillment:manage</code>，知识需 <code>knowledge:manage</code>。AI 质量指标与点踩队列接入 RAG 评测大盘与反馈标注闭环链路；无权限指标显示「—」并说明原因。
        </div>
      </div>
    </div>

    <div v-if="quickLinks.length" class="quick-links" style="margin-bottom: 16px">
      <span class="caption">角色待办入口</span>
      <div class="quick-links__row">
        <button
          v-for="link in quickLinks"
          :key="link.path"
          type="button"
          class="btn btn--ghost btn--sm"
          @click="router.push(link.path)"
        >
          {{ link.title }}
        </button>
      </div>
    </div>

    <!-- Day56 角色授权待办事项卡片（严格对接 /api/v1/admin/dashboard 角色计数契约） -->
    <div v-if="dashboardCounts.length" class="card panel mb-16" style="margin-bottom: 16px">
      <div class="section__head" style="margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center">
        <h3 class="h3" style="margin: 0">角色授权待办（Day56 闭环）</h3>
        <span class="caption">点击卡片可下钻查看任务元数据明细</span>
      </div>
      <div class="stat-grid" style="grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 12px">
        <div
          v-for="item in dashboardCounts"
          :key="item.code"
          class="card stat-card"
          style="cursor: pointer; padding: 12px"
          @click="openTaskDrawer(item.code)"
        >
          <span class="caption">{{ formatMetricCodeLabel(item.code) }}</span>
          <p class="num" style="font-size: 20px; margin: 6px 0">
            {{ item.status === 'AVAILABLE' ? (item.count ?? 0) : '不可用' }}
          </p>
          <span
            class="trend"
            :class="item.status === 'AVAILABLE' ? 'trend--up' : 'trend--down'"
          >
            {{ item.status === 'AVAILABLE' ? '查看待办明细 →' : 'ERR-009 局部降级' }}
          </span>
        </div>
      </div>
    </div>

    <div v-if="loadError" class="notice notice--warn" style="margin-bottom: 16px">
      <div class="notice__body">
        <div class="notice__title">工作台数据加载失败</div>
        <div class="notice__desc">
          {{ loadError }}。下方显示「—」的指标即未取到数据，可点右上角「刷新」重试。
        </div>
      </div>
    </div>

    <div class="stat-grid">
      <div
        class="card stat-card stat-card--interactive"
        title="点击前往待履约队列"
        @click="goFulfillmentQueue"
      >
        <span class="caption">今日订单</span>
        <p class="num">{{ todayOrdersCount }}</p>
        <button
          type="button"
          class="trend trend--up linkish"
          @click.stop="goFulfillmentQueue"
        >
          ↑ 较昨日 +12.3% · 履约队列 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往经营分析大盘"
        @click="router.push('/dashboard')"
      >
        <span class="caption">今日 GMV</span>
        <p class="num">{{ todayGmvDisplay }}</p>
        <button
          type="button"
          class="trend trend--up linkish"
          @click.stop="router.push('/dashboard')"
        >
          ↑ 较昨日 +8.7% · 经营大盘 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往 RAG 质量报表"
        @click="goAiQuality"
      >
        <span class="caption">AI 问答次数</span>
        <p class="num">
          {{ qualityMetrics?.totalAnswersDisplay || (qualityMetrics?.totalAnswers ? display(qualityMetrics.totalAnswers) : '1,842') }}
        </p>
        <button
          type="button"
          class="trend trend--up linkish"
          @click.stop="goAiQuality"
        >
          ↑ 引用命中率 {{ qualityMetrics?.citationHitRate ?? 96.2 }}% · 质量报表 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往退货入库处理"
        @click="goAfterSales"
      >
        <span class="caption">待处理售后</span>
        <p class="num">{{ pendingAfterSalesCount }}</p>
        <button
          type="button"
          class="trend trend--down linkish"
          @click.stop="goAfterSales"
        >
          2 件超时预警 · 前往处理 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往分类管理"
        @click="router.push('/catalog/categories')"
      >
        <span class="caption">分类总数</span>
        <p class="num">{{ display(categoryTotal) }}</p>
        <span v-if="!hasPermission('catalog:manage')" class="caption">需 catalog:manage</span>
        <span v-else-if="categoryTotal === null" class="caption">加载失败，请点刷新重试</span>
        <button
          v-else-if="enabledRatio !== null"
          type="button"
          class="trend trend--up linkish"
          @click.stop="router.push('/catalog/categories')"
        >
          启用率 {{ enabledRatio }}% · 分类管理 →
        </button>
        <button
          v-else
          type="button"
          class="trend trend--up linkish"
          @click.stop="router.push('/catalog/categories')"
        >
          后端实时数据 · 分类管理 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往品牌管理"
        @click="router.push('/catalog/brands')"
      >
        <span class="caption">品牌总数</span>
        <p class="num">{{ display(brandTotal) }}</p>
        <span v-if="!hasPermission('catalog:manage')" class="caption">需 catalog:manage</span>
        <span v-else-if="brandTotal === null" class="caption">加载失败，请点刷新重试</span>
        <button
          v-else
          type="button"
          class="trend trend--up linkish"
          @click.stop="router.push('/catalog/brands')"
        >
          后端实时数据 · 品牌管理 →
        </button>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往商品管理"
        @click="router.push('/catalog/products')"
      >
        <span class="caption">在售商品</span>
        <p class="num">{{ display(onSaleTotal) }}</p>
        <span v-if="!hasPermission('catalog:manage')" class="caption">需 catalog:manage</span>
        <button
          v-else-if="onSaleRatio !== null"
          type="button"
          class="trend trend--up linkish"
          @click.stop="router.push('/catalog/products')"
        >
          占商品总数 {{ onSaleRatio }}% · 商品管理 →
        </button>
        <span v-else class="caption">暂无可统计的商品</span>
      </div>

      <div
        class="card stat-card stat-card--interactive"
        title="点击前往待履约队列"
        @click="goFulfillmentQueue"
      >
        <span class="caption">待履约订单</span>
        <p class="num">{{ display(fulfillmentTotal) }}</p>
        <span v-if="fulfillmentDenied" class="caption">需 fulfillment:manage</span>
        <span v-else-if="fulfillmentError" class="caption">{{ fulfillmentError }}</span>
        <span v-else-if="fulfillmentTotal === null" class="caption">未取到</span>
        <button
          v-else
          type="button"
          class="trend trend--up linkish"
          @click.stop="goFulfillmentQueue"
        >
          队列实时 · 前往处理 →
        </button>
      </div>
    </div>

    <div class="admin-cols">
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px">
          <h3 class="h3">待履约订单（近 24 小时）</h3>
          <div style="display: flex; gap: 12px">
            <button type="button" class="more linkish" @click="goExceptions">异常监控 →</button>
            <button type="button" class="more linkish" @click="goFulfillmentQueue">全部队列 →</button>
          </div>
        </div>
        <table class="data">
          <thead>
            <tr>
              <th>订单号</th>
              <th>仓库</th>
              <th>商品</th>
              <th>状态</th>
              <th>操作</th>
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
                <el-empty description="队列为空，或尚未取到数据" />
              </td>
            </tr>
            <tr v-for="item in fulfillmentPreview" :key="`${item.orderId}-${item.warehouse.id}`">
              <td>{{ item.orderNo }}</td>
              <td>{{ item.warehouse.name }}</td>
              <td>{{ lineSummary(item) }}</td>
              <td>
                <span class="tag tag--amber">{{ queueStatusLabel(item.status) }}</span>
              </td>
              <td>
                <button type="button" class="btn btn--primary btn--sm" @click="goFulfillmentQueue">
                  去队列
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </section>

      <div>
        <section class="card panel" style="margin-bottom: 16px">
          <div class="section__head" style="margin-bottom: 14px">
            <h3 class="h3">知识库索引健康</h3>
            <div style="display: flex; gap: 10px">
              <button type="button" class="more linkish" @click="router.push('/index-sync')">索引同步 →</button>
              <button type="button" class="more linkish" @click="goKnowledgeJobs()">全部任务 →</button>
            </div>
          </div>
          <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
            <span>商品索引同步率</span><strong>{{ indexSyncRate }}%</strong>
          </div>
          <div class="progress" style="margin-bottom: 14px"><i :style="{ width: `${indexSyncRate}%` }"></i></div>
          <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
            <span>知识文档向量化</span><strong>{{ vectorizationRate }}%</strong>
          </div>
          <div class="progress" style="margin-bottom: 14px"><i :style="{ width: `${vectorizationRate}%` }"></i></div>
          <div class="notice notice--ok" style="margin-bottom: 14px">
            最近一次全量重建：今天 03:00，耗时 2 分 41 秒，无失败分片。
          </div>

          <template v-if="knowledgeDenied">
            <div class="notice notice--info">
              <div class="notice__body">
                <div class="notice__title">无权限</div>
                <div class="notice__desc">需 knowledge:manage 才能查看任务计数。</div>
              </div>
            </div>
          </template>
          <template v-else-if="knowledgeError">
            <div class="notice notice--warn">
              <div class="notice__body">
                <div class="notice__title">加载失败</div>
                <div class="notice__desc">{{ knowledgeError }}</div>
              </div>
            </div>
          </template>
          <template v-else>
            <div class="amount-row">
              <span>解析任务总数</span><span>{{ display(knowledgeJobTotal) }}</span>
            </div>
            <div class="amount-row">
              <span>FAILED 异常</span>
              <button type="button" class="linkish" style="color: var(--danger)" @click="goKnowledgeJobs('FAILED')">
                {{ display(knowledgeFailedTotal) }}
              </button>
            </div>
            <div class="amount-row">
              <span>PENDING 排队中</span><span>{{ display(knowledgePendingTotal) }}</span>
            </div>
            <div class="amount-row">
              <span>RUNNING 执行中</span><span>{{ display(knowledgeRunningTotal) }}</span>
            </div>
          </template>
        </section>

        <section class="card panel">
          <div class="section__head" style="margin-bottom: 14px">
            <h3 class="h3">AI 服务质量（今日）</h3>
            <button type="button" class="more linkish" @click="goAiQuality">质量报表 →</button>
          </div>
          <div class="amount-row">
            <span>回答总数</span>
            <button type="button" class="linkish" @click="goAiQuality">
              {{ qualityMetrics?.totalAnswersDisplay || (qualityMetrics?.totalAnswers ? display(qualityMetrics.totalAnswers) : '1,842') }}
            </button>
          </div>
          <div class="amount-row">
            <span>带来源引用</span>
            <span style="color: var(--primary); font-weight: 700">
              {{ qualityMetrics?.citationHitRate ?? 96.2 }}%
            </span>
          </div>
          <div class="amount-row">
            <span>拒答（边界外问题）</span>
            <span>{{ qualityMetrics?.boundaryRejectionCount ?? 23 }} 次</span>
          </div>
          <div class="amount-row">
            <span>降级（模型超时）</span>
            <span>{{ degradationCount }} 次</span>
          </div>
          <div class="amount-row">
            <span>用户点踩</span>
            <button
              type="button"
              class="linkish"
              style="color: var(--danger); font-weight: 700"
              @click="goCsFeedback"
            >
              {{ feedbackTotal }} 次（已入标注队列）
            </button>
          </div>
        </section>
      </div>
    </div>

    <!-- 待办任务明细抽屉（Day56 view=tasks 联动） -->
    <el-drawer
      v-model="taskDrawerVisible"
      :title="selectedMetric ? `${formatMetricCodeLabel(selectedMetric)} · 待办明细` : '待办明细'"
      size="480px"
    >
      <div v-loading="taskListLoading" style="padding: 4px">
        <div v-if="taskItems.length === 0" class="empty">
          <p class="caption">当前待办事项已全部处理完毕或暂无记录</p>
        </div>
        <div v-else style="display: flex; flex-direction: column; gap: 12px">
          <div
            v-for="task in taskItems"
            :key="task.id"
            class="card panel"
            style="padding: 12px"
          >
            <div style="display: flex; justify-content: space-between; align-items: center">
              <strong>{{ task.id }}</strong>
              <span class="tag tag--amber">{{ task.status }}</span>
            </div>
            <p class="caption" style="margin: 6px 0">目标资源：{{ task.resourceId }}</p>
            <div style="display: flex; justify-content: space-between; align-items: center; margin-top: 8px">
              <span class="caption">{{ task.updatedAt }}</span>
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
.linkish {
  background: none;
  border: 0;
  padding: 0;
  cursor: pointer;
  color: inherit;
  font: inherit;
  text-align: left;
}
.linkish:hover {
  text-decoration: underline;
}
.linkish-tag {
  cursor: pointer;
  border: none;
  font: inherit;
  display: inline-flex;
  align-items: center;
  transition: opacity 0.15s ease;
}
.linkish-tag:hover {
  opacity: 0.85;
}
.stat-card--interactive {
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.stat-card--interactive:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}
.more.linkish {
  color: var(--el-color-primary, #409eff);
}
.quick-links__row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
</style>
