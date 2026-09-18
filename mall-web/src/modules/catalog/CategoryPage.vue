<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ProductCard from '@/components/common/ProductCard.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { fetchBrands, fetchCategoryTree, searchProducts } from '@/api/catalog'
import type { CategoryNode, ProductSummary, SortKey } from '@/types/catalog'
import { useCartStore } from '@/stores/cart'
import { demoProductDetails } from '@/mocks/demo-data'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()
const cart = useCartStore()

const loading = ref(true)
const error = ref('')
const tree = ref<CategoryNode[]>([])
const brands = ref<string[]>([])
const items = ref<ProductSummary[]>([])
const total = ref(0)

const filters = reactive({
  categoryId: '',
  brand: '',
  minPrice: undefined as number | undefined,
  maxPrice: undefined as number | undefined,
  sort: 'relevance' as SortKey,
  page: 1,
  size: 8,
})

const activeCategoryName = computed(() => {
  const find = (nodes: CategoryNode[]): string | undefined => {
    for (const n of nodes) {
      if (n.id === filters.categoryId) return n.name
      if (n.children) {
        const hit = find(n.children)
        if (hit) return hit
      }
    }
    return undefined
  }
  return find(tree.value) || '全部分类'
})

function syncFromRoute() {
  filters.categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : ''
  filters.brand = typeof route.query.brand === 'string' ? route.query.brand : ''
  filters.sort = (typeof route.query.sort === 'string' ? route.query.sort : 'relevance') as SortKey
  filters.page = Number(route.query.page || 1) || 1
  filters.minPrice = route.query.minPrice ? Number(route.query.minPrice) : undefined
  filters.maxPrice = route.query.maxPrice ? Number(route.query.maxPrice) : undefined
}

async function writeRoute(replace = true) {
  const query: Record<string, string> = {}
  if (filters.categoryId) query.categoryId = filters.categoryId
  if (filters.brand) query.brand = filters.brand
  if (filters.sort && filters.sort !== 'relevance') query.sort = filters.sort
  if (filters.page > 1) query.page = String(filters.page)
  if (filters.minPrice != null) query.minPrice = String(filters.minPrice)
  if (filters.maxPrice != null) query.maxPrice = String(filters.maxPrice)
  await router[replace ? 'replace' : 'push']({ path: '/category', query })
}

async function loadMeta() {
  const [t, b] = await Promise.all([fetchCategoryTree(), fetchBrands()])
  tree.value = t
  brands.value = b
}

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    const res = await searchProducts({
      categoryId: filters.categoryId || undefined,
      brand: filters.brand || undefined,
      minPrice: filters.minPrice,
      maxPrice: filters.maxPrice,
      sort: filters.sort,
      page: filters.page,
      size: filters.size,
    })
    items.value = res.items
    total.value = res.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

async function refresh() {
  syncFromRoute()
  await loadList()
}

function onSelectCategory(id: string) {
  filters.categoryId = id
  filters.page = 1
  writeRoute(false)
}

function applyFilters() {
  filters.page = 1
  writeRoute(false)
}

function onPageChange(page: number) {
  filters.page = page
  writeRoute(false)
}

function goProduct(id: string) {
  router.push(`/product/${id}`)
}

async function onAddCart(p: ProductSummary) {
  const detail = demoProductDetails.find((x) => x.id === p.id)
  const sku = detail?.skus.find((s) => s.onSale && s.stockHint > 0)
  if (!sku) {
    ElMessage.warning('暂无可加购规格')
    return
  }
  try {
    await cart.add(p.id, sku.id, 1)
    ElMessage.success(`已加入购物车：${p.title}`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  }
}

onMounted(async () => {
  await loadMeta()
  await refresh()
})

watch(() => route.query, refresh)
</script>

<template>
  <div class="page-container category-page">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
      <el-breadcrumb-item>分类</el-breadcrumb-item>
      <el-breadcrumb-item>{{ activeCategoryName }}</el-breadcrumb-item>
    </el-breadcrumb>

    <header class="catalog-head">
      <div>
        <p class="typo-micro">商品分类</p>
        <h1 class="typo-h1">{{ activeCategoryName }}</h1>
      </div>
      <div class="catalog-count">
        <strong>{{ total }}</strong>
        <span class="typo-caption">件可售商品</span>
      </div>
    </header>

    <div class="layout">
      <aside class="side">
        <p class="typo-micro side__kicker">分类导航</p>
        <h2 class="typo-h3">分类</h2>
        <el-tree
          :data="tree"
          node-key="id"
          :props="{ label: 'name', children: 'children' }"
          highlight-current
          default-expand-all
          :current-node-key="filters.categoryId"
          @node-click="(data: CategoryNode) => onSelectCategory(data.id)"
        />
        <el-button class="clear" text type="primary" @click="onSelectCategory('')">
          清除分类
        </el-button>
      </aside>

      <section class="main">
        <div class="filters">
          <el-select v-model="filters.brand" clearable placeholder="品牌" style="width: 140px">
            <el-option v-for="b in brands" :key="b" :label="b" :value="b" />
          </el-select>
          <el-input-number
            v-model="filters.minPrice"
            :min="0"
            :controls="false"
            placeholder="最低价"
          />
          <span class="typo-caption">—</span>
          <el-input-number
            v-model="filters.maxPrice"
            :min="0"
            :controls="false"
            placeholder="最高价"
          />
          <el-select v-model="filters.sort" style="width: 140px">
            <el-option label="相关度" value="relevance" />
            <el-option label="价格从低到高" value="price_asc" />
            <el-option label="价格从高到低" value="price_desc" />
          </el-select>
          <el-button class="btn-brand" @click="applyFilters">应用筛选</el-button>
        </div>

        <p class="typo-caption result-meta">
          {{ activeCategoryName }} · 共 {{ total }} 件可售商品
        </p>

        <PageLoading v-if="loading" />
        <ErrorState v-else-if="error" :description="error" @retry="loadList" />
        <EmptyState
          v-else-if="!items.length"
          title="该分类下暂无商品"
          description="试试其他分类，或清除筛选条件。"
          action-text="清除筛选"
          @action="() => { filters.brand=''; filters.minPrice=undefined; filters.maxPrice=undefined; applyFilters() }"
        />
        <template v-else>
          <div class="grid">
            <ProductCard
              v-for="item in items"
              :key="item.id"
              :product="item"
              @click="goProduct(item.id)"
              @add-cart="onAddCart(item)"
            />
          </div>
          <div class="pager">
            <el-pagination
              background
              layout="prev, pager, next"
              :total="total"
              :page-size="filters.size"
              :current-page="filters.page"
              @current-change="onPageChange"
            />
          </div>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.category-page {
  padding: 18px 0 48px;
}

.crumb {
  margin-bottom: 18px;
}

.catalog-head {
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 22px;
  padding: 18px 0;
  border-top: 1px solid var(--border);
  border-bottom: 1px solid var(--border);
}

.catalog-head p,
.catalog-head h1 {
  margin: 0;
}

.catalog-head p {
  margin-bottom: 5px;
  color: var(--brand);
}

.catalog-count {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.catalog-count strong {
  color: var(--brand);
  font: 800 34px/1 var(--font-mono);
}

.layout {
  display: grid;
  grid-template-columns: 228px minmax(0, 1fr);
  gap: 24px;
  align-items: start;
}

.side {
  position: sticky;
  top: 96px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 16px;
  box-shadow: var(--shadow-sm);
}

.side h2 {
  margin: 0 0 12px;
}

.side__kicker {
  margin: 0 0 4px;
  color: var(--ai);
}

.clear {
  margin-top: 8px;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.result-meta {
  margin: 0 0 16px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .side {
    position: static;
    max-height: 220px;
    overflow-y: auto;
  }

  .grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 560px) {
  .catalog-head {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .catalog-count strong {
    font-size: 28px;
  }

  .filters :deep(.el-select),
  .filters :deep(.el-input-number) {
    width: calc(50% - 6px) !important;
  }

  .filters > .typo-caption {
    display: none;
  }

  .filters :deep(.el-button) {
    width: 100%;
  }
}
</style>
