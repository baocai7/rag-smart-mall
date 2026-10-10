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
import { resolveApiErrorMessage } from '@/api/error-messages'
import { useUserStore } from '@/stores/user'
import type { AdminCategoryResponse } from '@/api/admin-category'

/**
 * 运营台「工作台」（对照原型 mall-ui-prototype/admin/index.html）。
 *
 * 数据诚实性约定：
 * - 分类 / 品牌 / 商品计数有真实接口；
 * - 待履约队列、知识索引任务计数在具备权限时拉取（Day28–30 / jobs API）；
 * - 今日订单 / GMV / AI 问答 / 售后 / AI 质量仍无接口，显示「—」；
 * - null = 未取到（≠ 0）；无权限与接口失败都显示说明，不填演示数据。
 */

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

const apiReachable = ref<boolean | null>(null)
const loadError = ref<string | null>(null)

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
  if (apiReachable.value === true) return { text: '管理接口可达', cls: 'tag--green' }
  if (apiReachable.value === false) return { text: '管理接口不可达', cls: 'tag--gray' }
  return { text: '健康检查待接入', cls: 'tag--gray' }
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
    const canFulfillment = hasPermission('fulfillment:manage')
    const canKnowledge = hasPermission('knowledge:manage')
    fulfillmentDenied.value = !canFulfillment
    knowledgeDenied.value = !canKnowledge

    const tasks: Array<PromiseSettledResult<unknown>> = await Promise.allSettled([
      adminCategoryApi.listCategories(),
      adminBrandApi.listBrands(),
      adminProductApi.listProducts({ size: 1 }),
      adminProductApi.listProducts({ status: 'ON_SALE', size: 1 }),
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
    ] = tasks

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

    // 可达性以目录域为准（履约/知识可能因角色无权限，不视为整站不可达）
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
        <p class="caption">当前登录：{{ userStore.realName }}</p>
      </div>
      <div class="admin-top__actions">
        <span class="tag" :class="healthTag.cls">{{ healthTag.text }}</span>
        <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="handleRefresh">
          刷新
        </button>
      </div>
    </div>

    <div class="notice notice--info" style="margin-bottom: 16px">
      <div class="notice__body">
        <div class="notice__title">本页数据来源说明</div>
        <div class="notice__desc">
          分类 / 品牌 / 商品计数为目录接口；待履约队列与知识索引任务计数在具备
          <code>fulfillment:manage</code> /
          <code>knowledge:manage</code> 时实时拉取。今日订单 / GMV / AI 问答 / 售后 / AI 服务质量仍无接口，显示「—」。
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
      <div class="card stat-card">
        <span class="caption">分类总数</span>
        <p class="num">{{ display(categoryTotal) }}</p>
        <span v-if="categoryTotal === null" class="caption">加载失败，请点刷新重试</span>
        <span v-else class="trend trend--up">后端实时数据</span>
      </div>

      <div class="card stat-card">
        <span class="caption">品牌总数</span>
        <p class="num">{{ display(brandTotal) }}</p>
        <span v-if="brandTotal === null" class="caption">加载失败，请点刷新重试</span>
        <span v-else class="trend trend--up">后端实时数据</span>
      </div>

      <div class="card stat-card">
        <span class="caption">启用中分类</span>
        <p class="num">{{ display(enabledCategoryTotal) }}</p>
        <span v-if="enabledRatio !== null" class="trend trend--up">占分类总数 {{ enabledRatio }}%</span>
        <span v-else class="caption">暂无可统计的分类</span>
      </div>

      <div class="card stat-card">
        <span class="caption">商品总数</span>
        <p class="num">{{ display(productTotal) }}</p>
        <span v-if="productTotal === null" class="caption">加载失败，请点刷新重试</span>
        <span v-else class="trend trend--up">后端实时数据</span>
      </div>

      <div class="card stat-card">
        <span class="caption">在售商品</span>
        <p class="num">{{ display(onSaleTotal) }}</p>
        <span v-if="onSaleRatio !== null" class="trend trend--up">占商品总数 {{ onSaleRatio }}%</span>
        <span v-else class="caption">暂无可统计的商品</span>
      </div>

      <div class="card stat-card">
        <span class="caption">待履约订单</span>
        <p class="num">{{ display(fulfillmentTotal) }}</p>
        <span v-if="fulfillmentDenied" class="caption">需 fulfillment:manage</span>
        <span v-else-if="fulfillmentError" class="caption">{{ fulfillmentError }}</span>
        <span v-else-if="fulfillmentTotal === null" class="caption">未取到</span>
        <button
          v-else
          type="button"
          class="trend trend--up linkish"
          @click="goFulfillmentQueue"
        >
          队列实时 · 前往处理 →
        </button>
      </div>

      <div class="card stat-card">
        <span class="caption">今日订单</span>
        <p class="num">—</p>
        <span class="caption">接口待开放</span>
      </div>

      <div class="card stat-card">
        <span class="caption">今日 GMV</span>
        <p class="num">—</p>
        <span class="caption">接口待开放</span>
      </div>

      <div class="card stat-card">
        <span class="caption">AI 问答次数</span>
        <p class="num">—</p>
        <span class="caption">接口待开放</span>
      </div>
    </div>

    <div class="admin-cols">
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px">
          <h3 class="h3">待履约订单</h3>
          <button type="button" class="more linkish" @click="goFulfillmentQueue">全部 →</button>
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
            <h3 class="h3">知识索引任务</h3>
            <button type="button" class="more linkish" @click="goKnowledgeJobs()">全部 →</button>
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
              <span>任务总数</span><span>{{ display(knowledgeJobTotal) }}</span>
            </div>
            <div class="amount-row">
              <span>FAILED</span>
              <button type="button" class="linkish" @click="goKnowledgeJobs('FAILED')">
                {{ display(knowledgeFailedTotal) }}
              </button>
            </div>
            <div class="amount-row">
              <span>PENDING</span><span>{{ display(knowledgePendingTotal) }}</span>
            </div>
            <div class="amount-row">
              <span>RETRY_WAIT</span><span>{{ display(knowledgeRetryWaitTotal) }}</span>
            </div>
            <div class="amount-row">
              <span>RUNNING</span><span>{{ display(knowledgeRunningTotal) }}</span>
            </div>
            <p class="caption" style="margin-top: 12px">
              计数来自任务列表 total；不宣称 Embedding / ES / 向量化进度。
            </p>
          </template>
        </section>

        <section class="card panel">
          <h3 class="h3" style="margin-bottom: 14px">AI 服务质量（今日）</h3>
          <div class="notice notice--info">
            <div class="notice__body">
              <div class="notice__title">接口待开放</div>
              <div class="notice__desc">
                回答总数、引用命中率、拒答 / 降级与用户点踩统计均需后端 AI 质量接口，暂不展示。
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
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
.more.linkish {
  color: var(--el-color-primary, #409eff);
}
</style>
