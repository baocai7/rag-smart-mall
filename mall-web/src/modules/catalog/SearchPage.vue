<script setup lang="ts">
/** 搜索页将关键词与筛选写入 URL；区分请求不可用和响应声明的语义回退，实际检索模式以响应字段为准。 */
import { computed, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppPagination from '@/components/common/AppPagination.vue'
import AsyncState from '@/components/common/AsyncState.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import CatalogProductCard from '@/components/commerce/CatalogProductCard.vue'
import {
  canSimulateSearchEsDown,
  fetchBrands,
  fetchCategoryTree,
  searchProducts,
} from '@/api/domains/catalog/catalog.api'
import { runtimeConfig } from '@/app/runtime-config'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useQueryState } from '@/composables/useQueryState'
import { PRICE_RANGES, SEARCH_SORT_UNAVAILABLE, SORT_OPTIONS, priceRangeId } from '@/constants/catalog-media'
import { UI } from '@/constants/ui'
import type { CategoryNode, PageResult, ProductSummary, SortKey } from '@/types/catalog'
import { findCategoryByName } from '@/utils/catalog'
import searchEmptyIllustration from '@/assets/illustrations/ill-search-empty.svg'
import searchDegradedIllustration from '@/assets/illustrations/ill-search-degraded.svg'

type SearchModeParam = '' | 'bm25' | 'hybrid'

type SearchFilters = {
  q: string
  brand: string
  minPrice: number | undefined
  maxPrice: number | undefined
  sort: SortKey
  page: number
  es: string
  /** 仅真实搜索发送显式模式；即使请求 hybrid，响应仍可能声明 BM25_FALLBACK。 */
  mode: SearchModeParam
}

const isDev = import.meta.env.DEV
const realSearch = computed(() => runtimeConfig.VITE_USE_REAL_SEARCH_API)
const { addingId, addProduct } = useAddToCart()
const tree = ref<CategoryNode[]>([])
const brands = ref<string[]>([])
const draftQ = ref('')

/** 仅接受 bm25/hybrid 两个显式模式，其余输入视为省略，由接口决定默认模式。 */
function parseMode(raw: unknown): SearchModeParam {
  if (raw === 'bm25' || raw === 'hybrid') return raw
  return ''
}

const { read, write, route, router, watchRoute } = useQueryState<SearchFilters>(
  {
    q: '',
    brand: '',
    minPrice: undefined,
    maxPrice: undefined,
    sort: 'relevance',
    page: 1,
    es: '',
    mode: '',
  },
  (query) => ({
    q: typeof query.q === 'string' ? query.q : '',
    brand: typeof query.brand === 'string' ? query.brand : '',
    minPrice: query.minPrice != null && query.minPrice !== '' ? Number(query.minPrice) : undefined,
    maxPrice: query.maxPrice != null && query.maxPrice !== '' ? Number(query.maxPrice) : undefined,
    sort: (typeof query.sort === 'string' ? query.sort : 'relevance') as SortKey,
    page: Number(query.page || 1) || 1,
    es: typeof query.es === 'string' ? query.es : '',
    mode: parseMode(query.mode),
  }),
  (state) => ({
    q: state.q || undefined,
    brand: state.brand || undefined,
    minPrice: state.minPrice != null ? String(state.minPrice) : undefined,
    maxPrice: state.maxPrice != null ? String(state.maxPrice) : undefined,
    sort: state.sort !== 'relevance' ? state.sort : undefined,
    page: state.page > 1 ? String(state.page) : undefined,
    es: state.es || undefined,
    mode: state.mode || undefined,
  }),
)

const filters = ref(read())
const displayQ = computed(() => filters.value.q.replace(/\s*__es_down__/g, '').trim())
const activeRange = computed(() => priceRangeId(filters.value.minPrice, filters.value.maxPrice))
const assistantQuery = computed(() =>
  displayQ.value ? `/assistant?q=${encodeURIComponent(`${displayQ.value}怎么选`)}` : '/assistant?mode=guide',
)

const {
  data: result,
  state,
  error,
  execute: loadList,
  cancel,
} = useAsyncTask((signal) => {
  const keyword = displayQ.value
  const q =
    canSimulateSearchEsDown() &&
    filters.value.es === 'down' &&
    keyword &&
    !keyword.includes('__es_down__')
      ? `${keyword} __es_down__`
      : keyword || undefined
  return searchProducts(
    {
      q,
      brand: filters.value.brand || undefined,
      minPrice: filters.value.minPrice,
      maxPrice: filters.value.maxPrice,
      sort: filters.value.sort,
      page: filters.value.page,
      size: UI.defaultPageSize,
      onSaleOnly: true,
      mode:
        realSearch.value && filters.value.mode
          ? filters.value.mode
          : undefined,
    },
    signal,
  )
})

const pageResult = computed(() => result.value as PageResult<ProductSummary> | null)
/**
 * ES/依赖不可用（503）或限流（429）：不展示残留列表。
 * body.degraded（如 BM25_FALLBACK）仍展示关键词结果，另用横幅说明。
 */
const searchUnavailable = computed(
  () => state.value === 'degraded' || state.value === 'rateLimited',
)
const semanticFallback = computed(
  () => Boolean(pageResult.value?.degraded) && !searchUnavailable.value,
)
const items = computed(() => (searchUnavailable.value ? [] : pageResult.value?.items || []))
const total = computed(() => (searchUnavailable.value ? 0 : pageResult.value?.total || 0))
const suggest = computed(() => (searchUnavailable.value ? [] : pageResult.value?.suggest || []))
const unavailableMessage = computed(
  () =>
    error.value?.message ||
    pageResult.value?.message ||
    (state.value === 'rateLimited'
      ? '搜索请求过于频繁，请稍后重试。'
      : '搜索服务暂时不可用，请稍后重试。不会静默降级为数据库全表扫描结果。'),
)
const responseMode = computed(() => pageResult.value?.mode || '')
const statusCaption = computed(() => {
  if (searchUnavailable.value) return '搜索暂不可用'
  const modeHint = responseMode.value ? ` · ${responseMode.value}` : ''
  if (semanticFallback.value) {
    return `关键词结果 ${total.value} 件（语义检索暂不可用${modeHint}）`
  }
  if (pageResult.value?.indexStale) {
    return `找到 ${total.value} 件（索引同步中，已过滤失效${modeHint}）`
  }
  return `找到 ${total.value} 件相关商品${modeHint}`
})
const unavailableTraceId = computed(() => pageResult.value?.traceId || error.value?.traceId)
const emptyCategoryChips = [
  { label: '影音娱乐', to: '/category?scene=audio' },
  { label: '办公设备', to: '/category?scene=office' },
] as const

const COMMON_SEARCH_TYPOS: Record<string, string> = {
  降噪尔机: '降噪耳机',
  机械建盘: '机械键盘',
  蓝芽耳机: '蓝牙耳机',
  智能手坏: '智能手环',
  降噪耳塞机: '降噪耳机',
  头戴耳麦: '头戴式耳机',
}

/** 有限的本地错词表，仅生成建议供用户选择，不自动改写请求，也不是后端语义纠错结果。 */
const suggestedCorrection = computed(() => {
  const kw = displayQ.value.trim()
  if (!kw) return null
  if (COMMON_SEARCH_TYPOS[kw]) return COMMON_SEARCH_TYPOS[kw]
  for (const [typo, fixed] of Object.entries(COMMON_SEARCH_TYPOS)) {
    if (kw.includes(typo)) return kw.replace(typo, fixed)
  }
  return null
})
const emptyTitle = computed(() =>
  displayQ.value ? `没有找到“${displayQ.value}”相关商品` : '没有找到相关商品',
)
const emptyDescription = computed(() =>
  displayQ.value ? '可以试试下面相近的分类，或缩短关键词。' : '换个关键词试试，或让 AI 导购帮你找。',
)
const listState = computed(() => {
  if (searchUnavailable.value) return 'degraded'
  if (state.value === 'success' && !items.value.length) return 'empty'
  if (state.value === 'empty') return 'empty'
  return state.value
})

/** 模拟故障时先清除 es=down 参数，普通失败直接重新查询；本页不自动循环重试。 */
function retrySearch() {
  if (filters.value.es === 'down') clearEsDown()
  else void loadList()
}

function syncAndLoad() {
  filters.value = read()
  draftQ.value = displayQ.value
  void loadList()
}

/** 筛选变化默认回到第 1 页；通过 URL 驱动后续读取和请求，保留可分享的查询条件。 */
function apply(patch: Partial<SearchFilters>, push = true) {
  const next: SearchFilters = {
    ...filters.value,
    ...patch,
    page: patch.page ?? 1,
  }
  filters.value = next
  void write(next, !push)
}

function submitSearch() {
  apply({ q: draftQ.value.trim(), es: '' })
}

function goSuggest(name: string) {
  const hit = findCategoryByName(tree.value, name)
  void router.push(hit ? { path: '/category', query: { categoryId: hit.id } } : '/category')
}

/** 仅在 API 允许模拟时添加故障标记，不用于触发真实 ES 运维故障。 */
function simulateEsDown() {
  if (!canSimulateSearchEsDown()) return
  apply({ q: displayQ.value || '耳机', es: 'down' })
}

function clearEsDown() {
  apply({ es: '' })
}

watchRoute(syncAndLoad)
onUnmounted(cancel)

void fetchBrands().then((list) => {
  brands.value = list
})
void fetchCategoryTree().then((nodes) => {
  tree.value = nodes
})
</script>

<template>
  <div class="search-page">
    <section class="wrap search-hero">
      <form class="search-form" @submit.prevent="submitSearch">
        <input
          v-model="draftQ"
          type="search"
          placeholder="搜索商品，或直接问 AI…"
          aria-label="搜索商品"
        />
        <button class="btn btn--cta" type="submit">搜索</button>
      </form>
    </section>

    <section class="wrap search-content">
      <div class="section__head">
        <div>
          <span class="micro">搜索结果</span>
          <h1>
            <template v-if="displayQ">“{{ displayQ }}”</template>
            <template v-else>全部结果</template>
            <span class="caption"> · {{ statusCaption }}</span>
          </h1>
        </div>
        <RouterLink class="more" :to="assistantQuery">问 AI 怎么选 →</RouterLink>
      </div>

      <p v-if="realSearch" class="search-honesty caption">
        真实搜索旁路：`GET /search/products`（Day34）。默认随服务端；可请求 BM25 / hybrid。服务端
        `PRODUCT_HYBRID_SEARCH_ENABLED=false` 时 hybrid 会降级为 BM25_FALLBACK，不宣称 Embedding 全量可用。价格/库存为投影提示。
      </p>
      <p v-if="semanticFallback" class="search-honesty caption" role="status">
        {{ pageResult?.message || '语义检索暂不可用，已展示关键词结果。' }}
        <template v-if="pageResult?.degradationReason">
          （{{ pageResult.degradationReason }}）
        </template>
      </p>
      <p v-else-if="pageResult?.indexStale && !searchUnavailable" class="search-honesty caption" role="status">
        {{ pageResult?.message || '商品索引正在同步，已过滤失效商品。' }}
      </p>

      <div class="search-toolbar" aria-label="搜索筛选">
        <div v-if="realSearch">
          <span class="caption">检索模式</span>
          <div class="chips">
            <button
              class="chip"
              type="button"
              :class="{ active: !filters.mode }"
              title="省略 mode，由服务端默认（通常 BM25）"
              @click="apply({ mode: '' })"
            >
              默认
            </button>
            <button
              class="chip"
              type="button"
              :class="{ active: filters.mode === 'bm25' }"
              @click="apply({ mode: 'bm25' })"
            >
              BM25
            </button>
            <button
              class="chip"
              type="button"
              :class="{ active: filters.mode === 'hybrid' }"
              title="显式请求 hybrid；未开混合开关时服务端返回 BM25_FALLBACK"
              @click="apply({ mode: 'hybrid' })"
            >
              请求混合
            </button>
          </div>
        </div>
        <div>
          <span class="caption">价格</span>
          <div class="chips">
            <button
              v-for="range in PRICE_RANGES"
              :key="range.id"
              class="chip"
              type="button"
              :class="{ active: activeRange === range.id }"
              @click="apply({
                minPrice: 'minPrice' in range ? range.minPrice : undefined,
                maxPrice: 'maxPrice' in range ? range.maxPrice : undefined,
              })"
            >
              {{ range.label }}
            </button>
          </div>
        </div>
        <div>
          <span class="caption">品牌</span>
          <div class="chips">
            <button class="chip" type="button" :class="{ active: !filters.brand }" @click="apply({ brand: '' })">全部</button>
            <button
              v-for="brand in brands"
              :key="brand"
              class="chip"
              type="button"
              :class="{ active: filters.brand === brand }"
              @click="apply({ brand })"
            >
              {{ brand }}
            </button>
          </div>
        </div>
        <label class="search-onsale" title="公开目录仅展示可售商品，暂不提供无货筛选">
          <input type="checkbox" checked disabled />
          仅看有货
        </label>
        <div class="search-sort">
          <button
            v-for="option in SORT_OPTIONS"
            :key="option.key"
            type="button"
            :class="{ active: filters.sort === option.key }"
            @click="apply({ sort: option.key })"
          >
            {{ option.label }}
          </button>
          <button
            v-for="option in SEARCH_SORT_UNAVAILABLE"
            :key="option.key"
            type="button"
            disabled
            :title="option.title"
          >
            {{ option.label }}
          </button>
        </div>
      </div>

      <p v-if="isDev && canSimulateSearchEsDown()" class="search-dev">
        <button type="button" @click="simulateEsDown">模拟搜索不可用</button>
        <button v-if="route.query.es === 'down'" type="button" @click="clearEsDown">恢复搜索</button>
      </p>

      <ErrorState
        v-if="searchUnavailable"
        title="搜索暂不可用"
        :description="unavailableMessage"
        :trace-id="unavailableTraceId"
        :illustration="searchDegradedIllustration"
        illustration-alt="搜索索引连接暂时中断"
        :retry-text="filters.es === 'down' ? '恢复搜索' : '重试'"
        @retry="retrySearch"
      >
        <div class="catalog-empty__actions">
          <RouterLink class="btn btn--ghost" to="/category">去分类浏览</RouterLink>
          <RouterLink class="btn btn--primary" to="/assistant?mode=guide">问 AI 导购</RouterLink>
        </div>
      </ErrorState>

      <AsyncState
        v-else
        :status="listState"
        :error="error"
        :empty-title="emptyTitle"
        :empty-description="emptyDescription"
        :empty-illustration="searchEmptyIllustration"
        empty-illustration-alt="搜索无结果：放大镜检查空的商品展示台"
        @retry="loadList"
      >
        <div class="catalog-grid">
          <CatalogProductCard
            v-for="item in items"
            :key="item.id"
            :product="item"
            :highlight="displayQ"
            :adding="addingId === item.id"
            @add-cart="addProduct(item)"
          />
        </div>
        <AppPagination
          v-if="total > UI.defaultPageSize"
          class="catalog-pager"
          :page="filters.page"
          :page-size="UI.defaultPageSize"
          :total="total"
          @update:page="(page) => apply({ page })"
        />
        <template #empty>
          <div v-if="suggestedCorrection" class="search-did-you-mean">
            你是不是想找：
            <RouterLink
              :to="{ path: '/search', query: { q: suggestedCorrection } }"
              class="correction-link"
            >
              {{ suggestedCorrection }}
            </RouterLink>？或者看看下面相近的分类。
          </div>
          <div class="chips catalog-empty__actions">
            <button v-for="name in suggest" :key="name" class="chip" type="button" @click="goSuggest(name)">
              {{ name }}
            </button>
            <RouterLink
              v-for="chip in suggest.length ? [] : emptyCategoryChips"
              :key="chip.to"
              class="chip"
              :to="chip.to"
            >
              {{ chip.label }}
            </RouterLink>
            <RouterLink class="chip chip--ai" :to="assistantQuery">
              {{ displayQ ? `向 AI 助手咨询「${displayQ}」选购建议 →` : '让 AI 导购帮我找 →' }}
            </RouterLink>
          </div>
        </template>
      </AsyncState>
    </section>
  </div>
</template>

<style scoped>
.search-did-you-mean {
  margin-bottom: 16px;
  font-size: 14px;
  color: #6e6e73;
  text-align: center;
}
.correction-link {
  color: #0066cc;
  font-weight: 700;
  text-decoration: underline;
}
.correction-link:hover {
  color: #004499;
}
</style>
