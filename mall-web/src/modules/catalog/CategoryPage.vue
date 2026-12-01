<script setup lang="ts">
/** 分类页把筛选与分页写入 URL，列表通过 searchProducts 查询；页面场景到真实分类的映射是启发式匹配。 */
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppPagination from '@/components/common/AppPagination.vue'
import AsyncState from '@/components/common/AsyncState.vue'
import CatalogProductCard from '@/components/commerce/CatalogProductCard.vue'
import { fetchBrands, fetchCategoryTree, searchProducts } from '@/api/domains/catalog/catalog.api'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useQueryState } from '@/composables/useQueryState'
import {
  PRICE_RANGES,
  CATEGORY_SORT_UNAVAILABLE,
  SORT_OPTIONS,
  categoryIdFromScene,
  priceRangeId,
  sceneForCategoryId,
} from '@/constants/catalog-media'
import { UI } from '@/constants/ui'
import type { CategoryNode, PageResult, ProductSummary, SortKey } from '@/types/catalog'
import { notify } from '@/app/notify'
import { findCategory } from '@/utils/catalog'

type CategoryFilters = {
  categoryId: string
  scene: string
  brand: string
  minPrice: number | undefined
  maxPrice: number | undefined
  sort: SortKey
  page: number
}

const { addingId, addProduct } = useAddToCart()
const tree = ref<CategoryNode[]>([])
const brands = ref<string[]>([])

const { read, write, watchRoute } = useQueryState<CategoryFilters>(
  { categoryId: '', scene: '', brand: '', minPrice: undefined, maxPrice: undefined, sort: 'relevance', page: 1 },
  (query) => ({
    categoryId: typeof query.categoryId === 'string' ? query.categoryId : '',
    scene: typeof query.scene === 'string' ? query.scene : '',
    brand: typeof query.brand === 'string' ? query.brand : '',
    minPrice: query.minPrice != null && query.minPrice !== '' ? Number(query.minPrice) : undefined,
    maxPrice: query.maxPrice != null && query.maxPrice !== '' ? Number(query.maxPrice) : undefined,
    sort: (typeof query.sort === 'string' ? query.sort : 'relevance') as SortKey,
    page: Number(query.page || 1) || 1,
  }),
  (state) => ({
    categoryId: state.categoryId || undefined,
    scene: state.scene || undefined,
    brand: state.brand || undefined,
    minPrice: state.minPrice != null ? String(state.minPrice) : undefined,
    maxPrice: state.maxPrice != null ? String(state.maxPrice) : undefined,
    sort: state.sort !== 'relevance' ? state.sort : undefined,
    page: state.page > 1 ? String(state.page) : undefined,
  }),
)

const filters = ref(read())
/** 优先接受数字 ID 或已存在于树中的 ID；否则以场景关键词匹配一级分类，最后回退为约定 ID。 */
const activeCategoryId = computed(() => {
  const directId = filters.value.categoryId
  if (directId) {
    if (/^\d+$/.test(directId) || findCategory(tree.value, directId)) {
      return directId
    }
  }
  const scene = filters.value.scene || sceneForCategoryId(directId)
  if (scene && tree.value.length > 0) {
    const sceneKeywords: Record<string, string[]> = {
      audio: ['影音', '音频', '耳机', '音箱', 'AUDIO'],
      office: ['办公', '键盘', '鼠标', '支架', 'OFFICE'],
      home: ['智能家居', '家居', '温控', '灯饰', 'HOME'],
      wear: ['智能穿戴', '可穿戴', '穿戴', '手环', '手表', 'WEAR'],
      outdoor: ['出行', '户外', 'OUTDOOR'],
    }
    const keywords = sceneKeywords[scene] || [scene]
    for (const node of tree.value) {
      if (keywords.some((kw) => node.name.includes(kw) || (node.code && node.code.toUpperCase().includes(kw.toUpperCase())))) {
        return node.id
      }
    }
  }
  return directId || categoryIdFromScene(filters.value.scene) || ''
})
const categoryHit = computed(() =>
  activeCategoryId.value ? findCategory(tree.value, activeCategoryId.value) : null,
)
const subcategories = computed(() => {
  const hit = categoryHit.value
  if (!hit) return []
  if (hit.node.children?.length) return hit.node.children
  return hit.parent?.children || []
})
const activeRange = computed(() => priceRangeId(filters.value.minPrice, filters.value.maxPrice))
const heading = computed(() => categoryHit.value?.node.name || '全部商品')
const introCopy = computed(() =>
  categoryHit.value ? `精选${categoryHit.value.node.name}相关商品` : '浏览全部分类下的可售商品',
)

function categoryLink(id: string) {
  const scene = sceneForCategoryId(id)
  return { path: '/category', query: { categoryId: id, ...(scene ? { scene } : {}) } }
}

function resetFilters() {
  apply({
    categoryId: categoryHit.value?.parent?.id || categoryHit.value?.node.id || '',
    brand: '',
    minPrice: undefined,
    maxPrice: undefined,
    sort: 'relevance',
  })
  notify.success('已重置筛选')
}

const {
  data: result,
  state,
  error,
  execute: loadList,
  cancel,
} = useAsyncTask((signal) => {
  // 只把纯数字分类 ID 传给搜索接口；非数字场景映射可能仅影响页面标题，不形成接口分类过滤。
  const effectiveCatId = /^\d+$/.test(activeCategoryId.value) ? activeCategoryId.value : undefined
  return searchProducts(
    {
      categoryId: effectiveCatId,
      brand: filters.value.brand || undefined,
      minPrice: filters.value.minPrice,
      maxPrice: filters.value.maxPrice,
      sort: filters.value.sort,
      page: filters.value.page,
      size: UI.defaultPageSize,
      onSaleOnly: true,
    },
    signal,
  )
})

const items = computed(() => (result.value as PageResult<ProductSummary> | null)?.items || [])
const total = computed(() => (result.value as PageResult<ProductSummary> | null)?.total || 0)

function syncAndLoad() {
  filters.value = read()
  void loadList()
}

/** 合并筛选后默认回到第 1 页，再写入 URL；实际查询由路由监听触发。 */
function apply(patch: Partial<CategoryFilters>, push = true) {
  const next: CategoryFilters = {
    ...filters.value,
    ...patch,
    page: patch.page ?? 1,
  }
  if (patch.categoryId !== undefined) {
    next.scene = sceneForCategoryId(patch.categoryId) || ''
  }
  filters.value = next
  void write(next, !push)
}

function isRootActive(id: string) {
  return activeCategoryId.value === id || activeCategoryId.value.startsWith(`${id}-`)
}

/** 分类树与品牌并发加载；首次仅有 scene 时，树加载后再查询以尝试得到数字分类 ID。 */
async function loadMeta() {
  const [nextTree, nextBrands] = await Promise.all([fetchCategoryTree(), fetchBrands()])
  tree.value = nextTree
  brands.value = nextBrands
  // 首次只有 scene 时，分类树返回后重查；能否得到数字 ID 取决于名称/编码匹配。
  if (filters.value.scene && !filters.value.categoryId) {
    void loadList()
  }
}

onMounted(() => {
  void loadMeta()
})
watchRoute(syncAndLoad)
onUnmounted(cancel)
</script>

<template>
  <div class="category-page">
    <nav class="cat-nav" aria-label="商品分类">
      <div class="wrap">
        <button type="button" :class="{ active: !activeCategoryId }" :aria-current="!activeCategoryId ? 'page' : undefined" @click="apply({ categoryId: '', scene: '' })">
          全部商品
        </button>
        <button
          v-for="root in tree"
          :key="root.id"
          type="button"
          :class="{ active: isRootActive(root.id) }"
          :aria-current="isRootActive(root.id) ? 'page' : undefined"
          @click="apply({ categoryId: root.id })"
        >
          {{ root.name }}
        </button>
      </div>
    </nav>

    <section class="category-intro">
      <div class="wrap">
        <nav class="category-breadcrumb" aria-label="面包屑">
          <RouterLink to="/">首页</RouterLink>
          <template v-if="categoryHit">
            <template v-for="node in categoryHit.ancestors" :key="node.id">
              <span>/</span>
              <RouterLink :to="categoryLink(node.id)">{{ node.name }}</RouterLink>
            </template>
            <span>/</span>
            <strong>{{ categoryHit.node.name }}</strong>
          </template>
          <template v-else>
            <span>/</span>
            <strong>全部商品</strong>
          </template>
        </nav>
        <div class="category-intro__row">
          <div>
            <h1>{{ heading }}</h1>
            <p>{{ introCopy }}</p>
          </div>
          <span><strong>{{ total }}</strong> 件商品</span>
        </div>
      </div>
    </section>

    <section class="wrap category-content">
      <div class="catalog-filters" aria-label="商品筛选">
        <div v-if="subcategories.length" class="catalog-filter-row">
          <strong>分类</strong>
          <div class="chips">
            <button
              class="chip"
              type="button"
              :class="{ active: categoryHit?.parent ? activeCategoryId === categoryHit.parent.id : activeCategoryId === categoryHit?.node.id }"
              @click="apply({ categoryId: categoryHit?.parent?.id || categoryHit?.node.id || '' })"
            >
              全部
            </button>
            <button
              v-for="child in subcategories"
              :key="child.id"
              class="chip"
              type="button"
              :class="{ active: activeCategoryId === child.id }"
              @click="apply({ categoryId: child.id })"
            >
              {{ child.name }}
            </button>
          </div>
        </div>
        <div class="catalog-filter-row">
          <strong>品牌</strong>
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
        <div class="catalog-filter-row">
          <strong>价格</strong>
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
          <button
            class="catalog-filter-reset"
            type="button"
            @click="resetFilters"
          >
            重置
          </button>
        </div>
      </div>

      <div class="catalog-toolbar">
        <div class="catalog-sort" role="tablist" aria-label="排序">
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
            v-for="option in CATEGORY_SORT_UNAVAILABLE"
            :key="option.key"
            type="button"
            disabled
            :title="option.title"
          >
            {{ option.label }}
          </button>
        </div>
        <div class="catalog-toolbar__right">
          <span>共 {{ total }} 件可售商品</span>
        </div>
      </div>

      <AsyncState
        :status="state"
        :error="error"
        empty-title="没有找到匹配商品"
        empty-description="调整筛选条件，或者让 AI 导购推荐相近商品。"
        @retry="loadList"
      >
        <div class="catalog-grid">
          <CatalogProductCard
            v-for="item in items"
            :key="item.id"
            :product="item"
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
          <div class="catalog-empty__actions">
            <button class="btn btn--ghost" type="button" @click="resetFilters">
              重置筛选
            </button>
            <RouterLink class="btn btn--primary" to="/assistant?mode=guide">问 AI 导购</RouterLink>
          </div>
        </template>
      </AsyncState>
    </section>
  </div>
</template>
