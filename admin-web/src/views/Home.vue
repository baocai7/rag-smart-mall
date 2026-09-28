<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminCategoryApi } from '@/api/admin-category'
import { adminBrandApi } from '@/api/admin-brand'
import { adminProductApi } from '@/api/admin-product'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { useUserStore } from '@/stores/user'
import type { AdminCategoryResponse } from '@/api/admin-category'

/**
 * 运营台「工作台」（对照原型 mall-ui-prototype/admin/index.html）。
 *
 * 数据诚实性约定：
 * - 「分类总数 / 品牌总数 / 启用中分类 / 商品总数 / 在售商品」有真实接口，用实时数据；
 *   商品计数只取 `size=1` 的 `total`，不拉全量列表；
 * - 其余指标后端尚未开放接口，数值一律显示 `—` 并注明「接口待开放」，**不填演示数据**；
 * - `null` 表示「没取到」而不是「0」，二者在界面上必须区分（失败显示 `—`，成功才显示数字）。
 */

const userStore = useUserStore()

const loading = ref(false)

/** 分类列表；null = 未成功取到（≠ 空列表） */
const categories = ref<AdminCategoryResponse[] | null>(null)
/** 品牌总数；null = 未成功取到（≠ 空列表） */
const brandTotal = ref<number | null>(null)
/** 商品总数；null = 未成功取到（≠ 0） */
const productTotal = ref<number | null>(null)
/** 在售商品数；null = 未成功取到（≠ 0） */
const onSaleTotal = ref<number | null>(null)
/** 管理接口是否可达：null = 尚未探测 */
const apiReachable = ref<boolean | null>(null)
/**
 * 加载失败的中文原因（内联展示）。
 * ⚠️ 不再额外 `ElMessage.error`：`apiClient` 的响应拦截器已对每个失败请求统一弹提示，
 * 页面再弹一次会出现重复 toast。
 */
const loadError = ref<string | null>(null)

const categoryTotal = computed<number | null>(() => categories.value?.length ?? null)
const enabledCategoryTotal = computed<number | null>(
  () => categories.value?.filter((item) => item.enabled).length ?? null,
)

/** 启用占比：仅在总数 > 0 时可算，否则不给百分比，避免编造 */
const enabledRatio = computed<number | null>(() => {
  const total = categoryTotal.value
  const enabled = enabledCategoryTotal.value
  if (total === null || enabled === null || total === 0) return null
  return Math.round((enabled / total) * 100)
})

/** 在售占比：同「启用中分类」口径，仅在商品总数 > 0 时可算 */
const onSaleRatio = computed<number | null>(() => {
  const total = productTotal.value
  const onSale = onSaleTotal.value
  if (total === null || onSale === null || total === 0) return null
  return Math.round((onSale / total) * 100)
})

/**
 * 顶部状态标签。
 * ⚠️ 不做「全部系统正常」这类断言：`/actuator/health` 不在 dev 代理内，
 * 拿不到就显示中性文案，只用真实的管理接口可达性作为信号。
 */
const healthTag = computed<{ text: string; cls: string }>(() => {
  if (apiReachable.value === true) return { text: '管理接口可达', cls: 'tag--green' }
  if (apiReachable.value === false) return { text: '管理接口不可达', cls: 'tag--gray' }
  return { text: '健康检查待接入', cls: 'tag--gray' }
})

/** 没有真实数据时统一显示 ——，绝不用 0 冒充 */
function display(value: number | null): string {
  return value === null ? '—' : String(value)
}

/** 拉取真实数据；单个接口失败不影响另一个，失败经 error-messages 转中文提示 */
async function loadDashboard(showFeedback = false): Promise<void> {
  loading.value = true
  const errors: unknown[] = []

  try {
    const [categoryResult, brandResult, productResult, onSaleResult] = await Promise.allSettled([
      adminCategoryApi.listCategories(),
      adminBrandApi.listBrands(),
      // 只要 `total`，故 size=1，不拉全量
      adminProductApi.listProducts({ size: 1 }),
      adminProductApi.listProducts({ status: 'ON_SALE', size: 1 }),
    ])

    if (categoryResult.status === 'fulfilled') {
      categories.value = categoryResult.value
    } else {
      categories.value = null
      errors.push(categoryResult.reason)
    }

    if (brandResult.status === 'fulfilled') {
      brandTotal.value = brandResult.value.length
    } else {
      brandTotal.value = null
      errors.push(brandResult.reason)
    }

    // 商品接口失败时只把对应指标置 null，分类 / 品牌照常展示
    if (productResult.status === 'fulfilled') {
      productTotal.value = productResult.value.total
    } else {
      productTotal.value = null
      errors.push(productResult.reason)
    }

    if (onSaleResult.status === 'fulfilled') {
      onSaleTotal.value = onSaleResult.value.total
    } else {
      onSaleTotal.value = null
      errors.push(onSaleResult.reason)
    }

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
          仅「分类总数 / 品牌总数 / 启用中分类 / 商品总数 / 在售商品」为后端实时数据；「今日订单 / 今日 GMV / AI 问答次数 /
          待处理售后 / 待履约订单 / 知识库索引健康 / AI 服务质量」对应的后端接口尚未开放，一律留空显示「—」，不做演示数据填充。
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

      <!-- 以下 4 张为原型卡片，后端尚无对应接口，数值留空 -->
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

      <div class="card stat-card">
        <span class="caption">待处理售后</span>
        <p class="num">—</p>
        <span class="caption">接口待开放</span>
      </div>
    </div>

    <div class="admin-cols">
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px">
          <h3 class="h3">待履约订单（近 24 小时）</h3>
          <!-- 后端无订单查询接口、前端亦无订单列表页，故保留原型外观但不做可点击的假链接 -->
          <span class="more">全部 →</span>
        </div>
        <table class="data">
          <thead>
            <tr>
              <th>订单号</th>
              <th>商品</th>
              <th>金额</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td colspan="5">
                <el-empty description="后端尚未提供订单查询接口" />
              </td>
            </tr>
          </tbody>
        </table>
      </section>

      <div>
        <section class="card panel" style="margin-bottom: 16px">
          <h3 class="h3" style="margin-bottom: 14px">知识库索引健康</h3>
          <div class="notice notice--info">
            <div class="notice__body">
              <div class="notice__title">接口待开放</div>
              <div class="notice__desc">
                商品索引同步率、知识文档向量化进度与最近一次全量重建记录均需后端索引接口，暂不展示。
              </div>
            </div>
          </div>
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
