<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ChatDotRound, Search, ShoppingCart } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import ProductCard from '@/components/common/ProductCard.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { demoCategories, demoProductDetails } from '@/mocks/demo-data'
import { fetchHomeProducts } from '@/api/catalog'
import { fetchHomeRecommendations, type RecommendItem } from '@/api/recommend'
import type { ProductSummary } from '@/types/catalog'
import { useCartStore } from '@/stores/cart'

const router = useRouter()
const cart = useCartStore()

const loading = ref(true)
const heroKeyword = ref('')
const products = ref<ProductSummary[]>([])
const recommends = ref<RecommendItem[]>([])
const recommendLoading = ref(true)

onMounted(async () => {
  try {
    products.value = await fetchHomeProducts()
  } finally {
    loading.value = false
  }
  try {
    recommends.value = await fetchHomeRecommendations()
  } finally {
    recommendLoading.value = false
  }
})

function onHeroSearch() {
  const q = heroKeyword.value.trim()
  router.push({ path: '/search', query: q ? { q } : {} })
}

function goCategory(id?: string) {
  router.push({ path: '/category', query: id ? { categoryId: id } : {} })
}

function goProduct(id: string) {
  router.push(`/product/${id}`)
}

function goAssistant() {
  router.push('/assistant')
}

async function onAddCart(product: ProductSummary) {
  const detail = demoProductDetails.find((p) => p.id === product.id)
  const sku = detail?.skus.find((s) => s.onSale && s.stockHint > 0)
  if (!sku) {
    ElMessage.warning('暂无可加购规格，请进入详情选择')
    return
  }
  try {
    await cart.add(product.id, sku.id, 1)
    ElMessage.success(`已加入购物车：${product.title}`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  }
}
</script>

<template>
  <div class="home-page">
    <section class="hero" aria-label="品牌主视觉">
      <img
        class="hero__backdrop"
        :src="demoProductDetails[0].cover.replace('w=600', 'w=1600')"
        alt=""
        aria-hidden="true"
      />
      <div class="hero__wash" aria-hidden="true" />
      <div class="hero__content motion-rise">
        <p class="hero__eyebrow">有依据的 AI 购物助手</p>
        <h1 class="hero__brand">智购</h1>
        <p class="hero__tagline">先把问题问清楚，再把合适的商品带回家。</p>
        <div class="hero__cta">
          <el-input
            v-model="heroKeyword"
            size="large"
            class="hero__search"
            placeholder="输入关键词，或直接问 AI"
            clearable
            @keyup.enter="onHeroSearch"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
          <el-button class="btn-brand" size="large" @click="onHeroSearch">搜索</el-button>
          <el-button class="btn-ai" size="large" :icon="ChatDotRound" @click="goAssistant">
            问 AI
          </el-button>
        </div>
        <div class="hero__proof">
          <span><i />商品资料可追溯</span>
          <span><i />AI 回答标注来源</span>
          <span><i />价格库存实时确认</span>
        </div>
      </div>
    </section>

    <section class="page-container signal-ribbon" aria-label="购物信号">
      <div>
        <el-icon class="signal-ribbon__icon"><Search /></el-icon>
        <strong>搜索不只返回结果</strong>
        <span class="typo-caption">还会告诉你为什么匹配</span>
      </div>
      <div>
        <el-icon class="signal-ribbon__icon"><ChatDotRound /></el-icon>
        <strong>AI 回答带来源</strong>
        <span class="typo-caption">没有依据时会明确拒答</span>
      </div>
      <div>
        <el-icon class="signal-ribbon__icon"><ShoppingCart /></el-icon>
        <strong>价格以结算为准</strong>
        <span class="typo-caption">库存和金额由服务端确认</span>
      </div>
    </section>

    <section class="page-container section">
      <div class="section__head">
        <div>
          <p class="typo-micro section__kicker">场景分类</p>
          <h2 class="typo-h2">按场景逛</h2>
        </div>
        <el-button text class="link-more" @click="goCategory()">查看全部 →</el-button>
      </div>
      <div class="category-strip" role="list">
        <button
          v-for="item in demoCategories"
          :key="item.id"
          type="button"
          class="category-chip"
          role="listitem"
          @click="goCategory(item.id)"
        >
          {{ item.name }}
        </button>
      </div>
    </section>

    <section class="page-container section">
      <div class="section__head">
        <div>
          <p class="typo-micro section__kicker">精选推荐</p>
          <h2 class="typo-h2">为你精选</h2>
        </div>
        <span class="typo-caption rec-hint">热门 · 新品 · 场景规则</span>
      </div>

      <PageLoading v-if="recommendLoading" text="正在为你挑选…" />

      <EmptyState
        v-else-if="!recommends.length"
        title="还没有推荐"
        description="选择一个购物场景，或者告诉 AI 导购你想买什么。"
        action-text="试试 AI 导购"
        @action="router.push({ path: '/assistant', query: { mode: 'guide' } })"
      />

      <div v-else class="product-grid rec-grid">
        <div v-for="item in recommends" :key="item.product.id" class="rec-item">
          <ProductCard
            :product="item.product"
            @click="goProduct(item.product.id)"
            @add-cart="onAddCart(item.product)"
          />
          <p class="rec-reason" :data-channel="item.channel">
            <el-icon><ChatDotRound /></el-icon>{{ item.reason }}
          </p>
        </div>
      </div>
    </section>

    <section class="page-container section">
      <div class="section__head">
        <div>
          <p class="typo-micro section__kicker">编辑精选</p>
          <h2 class="typo-h2">今天值得看</h2>
        </div>
        <span class="typo-micro on-sale">正在热卖</span>
      </div>

      <PageLoading v-if="loading" text="信号同步中…" />

      <EmptyState
        v-else-if="!products.length"
        title="空"
        description="暂无上架商品。可先体验 AI 问答。"
        action-text="问 AI"
        @action="goAssistant"
      />

      <div v-else class="product-grid">
        <ProductCard
          v-for="item in products"
          :key="item.id"
          :product="item"
          @click="goProduct(item.id)"
          @add-cart="onAddCart(item)"
        />
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  position: relative;
  min-height: 520px;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-items: center;
  color: var(--ink);
  overflow: hidden;
  padding: 36px max(28px, calc((100% - var(--content-max)) / 2));
  background: var(--bg-muted);
  border-bottom: 1px solid var(--border);
}

.hero__backdrop {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 48%;
  opacity: 0.88;
  pointer-events: none;
}

.hero__wash {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    105deg,
    rgba(246, 244, 241, 0.92) 0%,
    rgba(246, 244, 241, 0.72) 48%,
    rgba(246, 244, 241, 0.35) 100%
  );
  pointer-events: none;
}

.hero__content {
  position: relative;
  z-index: 1;
  width: min(100%, 760px);
  padding: 32px 0 28px;
}

.hero__eyebrow {
  margin: 0 0 14px;
  color: var(--brand);
  font-size: 13px;
  font-weight: 700;
}

.hero__brand {
  margin: 0;
  font-family: var(--font-display);
  font-size: var(--fs-hero);
  line-height: var(--lh-hero);
  font-weight: 800;
  letter-spacing: 0;
}

.hero__tagline {
  margin: 18px 0 0;
  font-size: 17px;
  line-height: 1.55;
  color: var(--ink-secondary);
  max-width: 22em;
  font-weight: 500;
}

.hero__cta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 32px;
  align-items: stretch;
}

.hero__search {
  width: min(100%, 360px);
}

.hero__search :deep(.el-input__wrapper) {
  border-radius: 8px !important;
  box-shadow: 0 0 0 1px var(--border) inset, var(--shadow-sm) !important;
  min-height: 44px;
}

.hero__proof {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  margin-top: 28px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.hero__proof span {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.hero__proof i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ai);
  box-shadow: 0 0 0 4px var(--ai-soft);
}

.signal-ribbon {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0;
  border-bottom: 1px solid var(--border);
}

.signal-ribbon > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-height: 112px;
  padding: 20px 18px;
  border-left: 1px solid var(--border);
}

.signal-ribbon > div:last-child {
  border-right: 1px solid var(--border);
}

.signal-ribbon__icon {
  color: var(--brand);
  font-size: 18px;
}

.signal-ribbon strong {
  font-size: 16px;
}

.signal-ribbon .typo-caption {
  margin: 0;
}

.section {
  padding-top: var(--space-4);
}

.section__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: var(--space-3);
}

.section__head h2 {
  margin: 0;
  font-family: var(--font-display);
}

.section__kicker {
  margin: 0 0 5px;
  color: var(--brand);
}

.link-more {
  font-weight: 700 !important;
}

.on-sale {
  color: var(--action);
  background: #ffedd5;
  border: 0;
  border-radius: var(--radius-md);
  padding: 2px 8px;
}

.category-strip {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.rec-hint {
  color: var(--ink-tertiary);
}

.rec-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rec-reason {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin: 0 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--ai);
}

.rec-reason .el-icon {
  flex: 0 0 auto;
  font-size: 13px;
}

.rec-reason[data-channel='SCENE'] {
  color: var(--ink-secondary);
}

.category-chip {
  flex: 0 0 auto;
  height: 40px;
  padding: 0 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  background: var(--bg-surface);
  color: var(--ink);
  font-size: var(--fs-body);
  font-weight: 700;
  cursor: pointer;
  transition: background 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}

.category-chip:hover {
  background: var(--brand-soft);
  color: var(--brand);
  border-color: var(--brand);
  transform: translateY(-1px);
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

@media (max-width: 1100px) {
  .product-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 800px) {
  .hero {
    min-height: 0;
    grid-template-columns: 1fr;
    gap: 24px;
    padding: 36px 16px 44px;
  }

  .hero__content {
    width: 100%;
    padding: 18px 0 0;
  }

  .hero__backdrop {
    opacity: 0.78;
  }

  .hero__wash {
    background: rgba(246, 244, 241, 0.86);
  }

  .hero__brand {
    font-size: 64px;
  }

  .signal-ribbon {
    grid-template-columns: 1fr;
  }

  .signal-ribbon > div,
  .signal-ribbon > div:last-child {
    min-height: 0;
    border-right: 1px solid var(--border);
    border-bottom: 1px solid var(--border);
  }

  .product-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
