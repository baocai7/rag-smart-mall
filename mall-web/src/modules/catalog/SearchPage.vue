<script setup lang="ts">
import { reactive, ref, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ProductCard from '@/components/common/ProductCard.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import DegradedBanner from '@/components/common/DegradedBanner.vue'
import { fetchBrands, searchProducts } from '@/api/catalog'
import type { ProductSummary, SortKey } from '@/types/catalog'
import { useCartStore } from '@/stores/cart'
import { demoCategories, demoProductDetails } from '@/mocks/demo-data'
import searchEmptyIllustration from '@/assets/illustrations/ill-search-empty.svg'
import searchDegradedIllustration from '@/assets/illustrations/ill-search-degraded.svg'

const route = useRoute()
const router = useRouter()
const cart = useCartStore()

async function onAddCart(item: ProductSummary) {
  const detail = demoProductDetails.find((x) => x.id === item.id)
  const sku = detail?.skus.find((s) => s.onSale && s.stockHint > 0)
  if (!sku) {
    ElMessage.warning('暂无可加购规格')
    return
  }
  try {
    await cart.add(item.id, sku.id, 1)
    ElMessage.success(`已加入购物车：${item.title}`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  }
}

const loading = ref(true)
const brands = ref<string[]>([])
const items = ref<ProductSummary[]>([])
const total = ref(0)
const suggest = ref<string[]>([])
const degraded = ref(false)
const degradeMessage = ref('')
const traceId = ref('')

const filters = reactive({
  q: '',
  categoryId: '',
  brand: '',
  sort: 'relevance' as SortKey,
  page: 1,
  size: 8,
})

function syncFromRoute() {
  filters.q = typeof route.query.q === 'string' ? route.query.q : ''
  filters.categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : ''
  filters.brand = typeof route.query.brand === 'string' ? route.query.brand : ''
  filters.sort = (typeof route.query.sort === 'string' ? route.query.sort : 'relevance') as SortKey
  filters.page = Number(route.query.page || 1) || 1
  if (route.query.es === 'down' && filters.q && !filters.q.includes('__es_down__')) {
    filters.q = `${filters.q} __es_down__`
  }
}

async function writeRoute() {
  const query: Record<string, string> = {}
  const cleanQ = filters.q.replace(/\s*__es_down__/g, '').trim()
  if (cleanQ) query.q = cleanQ
  if (filters.categoryId) query.categoryId = filters.categoryId
  if (filters.brand) query.brand = filters.brand
  if (filters.sort !== 'relevance') query.sort = filters.sort
  if (filters.page > 1) query.page = String(filters.page)
  if (route.query.es === 'down') query.es = 'down'
  await router.replace({ path: '/search', query })
}

async function loadList() {
  loading.value = true
  degraded.value = false
  try {
    const q =
      route.query.es === 'down' && filters.q && !filters.q.includes('__es_down__')
        ? `${filters.q} __es_down__`
        : filters.q
    const res = await searchProducts({
      q: q || undefined,
      categoryId: filters.categoryId || undefined,
      brand: filters.brand || undefined,
      sort: filters.sort,
      page: filters.page,
      size: filters.size,
    })
    items.value = res.items
    total.value = res.total
    suggest.value = res.suggest || []
    degraded.value = Boolean(res.degraded)
    degradeMessage.value = res.message || ''
    traceId.value = res.traceId || ''
  } finally {
    loading.value = false
  }
}

async function refresh() {
  syncFromRoute()
  await loadList()
}

function apply() {
  filters.page = 1
  writeRoute().then(loadList)
}

function onPageChange(page: number) {
  filters.page = page
  writeRoute().then(loadList)
}

function goSuggest(name: string) {
  const cat = demoCategories.find((c) => c.name === name)
  router.push({ path: '/category', query: cat ? { categoryId: cat.id } : {} })
}

function simulateEsDown() {
  router.replace({
    path: '/search',
    query: { ...route.query, q: filters.q.replace(/\s*__es_down__/g, '').trim() || '耳机', es: 'down' },
  })
}

function clearEsDown() {
  const q = { ...route.query }
  delete q.es
  router.replace({ path: '/search', query: q })
}

onMounted(async () => {
  brands.value = await fetchBrands()
  await refresh()
})

watch(() => route.query, refresh)
</script>

<template>
  <div class="page-container search-page">
    <DegradedBanner
      v-if="degraded"
      type="danger"
      :message="`${degradeMessage} traceId: ${traceId}`"
    />

    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
      <el-breadcrumb-item>搜索</el-breadcrumb-item>
    </el-breadcrumb>

    <div class="head">
      <div>
        <p class="typo-micro head__kicker">智能匹配</p>
        <h1 class="typo-h1">
          <template v-if="filters.q.replace(/\s*__es_down__/g, '').trim()">
            “{{ filters.q.replace(/\s*__es_down__/g, '').trim() }}”
          </template>
          <template v-else>全部结果</template>
          <span class="typo-caption">共 {{ total }} 件</span>
        </h1>
      </div>
      <div class="demo-actions">
        <el-button size="small" @click="simulateEsDown">模拟 ES 故障</el-button>
        <el-button v-if="route.query.es === 'down'" size="small" type="primary" @click="clearEsDown">
          恢复搜索
        </el-button>
      </div>
    </div>

    <div class="layout">
      <aside class="side">
        <h2 class="typo-h3">筛选</h2>
        <label class="typo-caption">分类</label>
        <el-select v-model="filters.categoryId" clearable placeholder="全部分类" style="width: 100%">
          <el-option
            v-for="c in demoCategories"
            :key="c.id"
            :label="c.name"
            :value="c.id"
          />
        </el-select>
        <label class="typo-caption">品牌</label>
        <el-select v-model="filters.brand" clearable placeholder="全部品牌" style="width: 100%">
          <el-option v-for="b in brands" :key="b" :label="b" :value="b" />
        </el-select>
        <label class="typo-caption">排序</label>
        <el-select v-model="filters.sort" style="width: 100%">
          <el-option label="相关度" value="relevance" />
          <el-option label="价格从低到高" value="price_asc" />
          <el-option label="价格从高到低" value="price_desc" />
        </el-select>
        <el-button class="btn-brand" style="width: 100%" @click="apply">应用</el-button>
      </aside>

      <section class="main">
        <PageLoading v-if="loading" />
        <ErrorState
          v-else-if="degraded"
          title="搜索不可用"
          :description="degradeMessage"
          :trace-id="traceId"
          :illustration="searchDegradedIllustration"
          illustration-alt="搜索索引连接暂时中断"
          @retry="clearEsDown"
        />
        <EmptyState
          v-else-if="!items.length"
          title="没有找到相关商品"
          description="可以试试推荐分类，或缩短关键词。"
          :illustration="searchEmptyIllustration"
          illustration-alt="放大镜检查空的商品展示台"
        >
          <div v-if="suggest.length" class="suggest">
            <el-button
              v-for="s in suggest"
              :key="s"
              @click="goSuggest(s)"
            >
              {{ s }}
            </el-button>
          </div>
        </EmptyState>
        <template v-else>
          <div class="grid">
            <ProductCard
              v-for="item in items"
              :key="item.id"
              :product="item"
              @click="router.push(`/product/${item.id}`)"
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
.search-page {
  padding: 18px 0 48px;
}

.crumb {
  margin: 16px 0;
}

.head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: 22px;
  padding: 18px 0;
  border-top: 1px solid var(--border);
  border-bottom: 1px solid var(--border);
}

.head h1 {
  margin: 0;
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.head__kicker {
  margin: 0 0 5px;
  color: var(--brand);
}

.layout {
  display: grid;
  grid-template-columns: 228px minmax(0, 1fr);
  gap: 24px;
}

.side {
  position: sticky;
  top: 96px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  box-shadow: var(--shadow-sm);
}

.side h2 {
  margin: 0 0 4px;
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

.suggest {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
  margin-top: 12px;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .side {
    position: static;
    display: grid;
    grid-template-columns: repeat(3, 1fr);
  }

  .side h2,
  .side :deep(.el-button) {
    grid-column: 1 / -1;
  }

  .grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 620px) {
  .head {
    align-items: flex-start;
    flex-direction: column;
  }

  .demo-actions {
    display: flex;
    flex-wrap: wrap;
  }

  .side {
    grid-template-columns: 1fr;
  }
}
</style>
