<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ChatDotRound } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { fetchProductDetail } from '@/api/catalog'
import type { ProductDetail, ProductSku } from '@/types/catalog'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { useAssistantUiStore } from '@/stores/assistantUi'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const assistantUi = useAssistantUiStore()
const adding = ref(false)

const loading = ref(true)
const product = ref<ProductDetail | null>(null)
const notFound = ref(false)
const activeImage = ref(0)
const quantity = ref(1)
const selected = ref<Record<string, string>>({})
const activeTab = ref('detail')

const matchedSku = computed<ProductSku | null>(() => {
  if (!product.value) return null
  const axes = product.value.specAxes
  const fullySelected = axes.every((a) => selected.value[a.name])
  if (!fullySelected) return null
  return (
    product.value.skus.find((sku) =>
      axes.every((a) => sku.specs[a.name] === selected.value[a.name]),
    ) || null
  )
})

const ctaDisabledReason = computed(() => {
  if (!product.value) return '商品不可用'
  if (!product.value.specAxes.length) return ''
  if (!matchedSku.value) return '请选择完整规格'
  if (!matchedSku.value.onSale) return '该规格不可售'
  if (matchedSku.value.stockHint <= 0) return '该规格暂无库存'
  return ''
})

const displayPrice = computed(
  () => matchedSku.value?.price || product.value?.price || '—',
)

async function load() {
  loading.value = true
  notFound.value = false
  product.value = null
  try {
    const id = String(route.params.id)
    const detail = await fetchProductDetail(id)
    if (!detail) {
      notFound.value = true
      return
    }
    product.value = detail
    activeImage.value = 0
    quantity.value = 1
    selected.value = {}
    // Preselect first available combination values lightly
    detail.specAxes.forEach((axis) => {
      selected.value[axis.name] = axis.values[0]
    })
  } finally {
    loading.value = false
  }
}

function selectSpec(name: string, value: string) {
  selected.value[name] = value
}

function requireLogin(returnUrl: string) {
  router.push({ path: '/login', query: { returnUrl } })
}

async function addCart() {
  if (ctaDisabledReason.value) {
    ElMessage.warning(ctaDisabledReason.value)
    return
  }
  if (!matchedSku.value || !product.value) return
  adding.value = true
  try {
    await cart.add(product.value.id, matchedSku.value.id, quantity.value)
    ElMessage.success(auth.isLoggedIn ? '已加入购物车' : '已加入临时购物车，登录后可合并结算')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  } finally {
    adding.value = false
  }
}

async function buyNow() {
  if (ctaDisabledReason.value) {
    ElMessage.warning(ctaDisabledReason.value)
    return
  }
  if (!matchedSku.value || !product.value) return
  adding.value = true
  try {
    await cart.add(product.value.id, matchedSku.value.id, quantity.value)
    if (!auth.isLoggedIn) {
      requireLogin('/checkout')
      return
    }
    router.push('/checkout')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  } finally {
    adding.value = false
  }
}

function askAi() {
  assistantUi.openDrawer({
    productId: product.value?.id,
    question: product.value
      ? `关于「${product.value.title}」的使用方法与注意事项`
      : undefined,
  })
}

watch(() => route.params.id, load, { immediate: true })
</script>

<template>
  <div class="page-container detail-page">
    <PageLoading v-if="loading" text="加载商品详情…" />

    <ErrorState
      v-else-if="notFound"
      title="商品不存在或已下架"
      description="公开接口仅返回可售商品，下架商品不可直接访问。"
      retry-text="返回首页"
      @retry="router.push('/')"
    />

    <template v-else-if="product">
      <el-breadcrumb separator="/" class="crumb">
        <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
        <el-breadcrumb-item :to="{ path: '/category', query: { categoryId: product.categoryId } }">
          {{ product.categoryName }}
        </el-breadcrumb-item>
        <el-breadcrumb-item>{{ product.title }}</el-breadcrumb-item>
      </el-breadcrumb>

      <div class="hero-grid">
        <div class="gallery">
          <div class="gallery__label typo-micro">
            <span>商品图片</span>
            <span>{{ String(activeImage + 1).padStart(2, '0') }} / {{ String(product.images.length).padStart(2, '0') }}</span>
          </div>
          <div class="gallery__main">
            <img :src="product.images[activeImage] || product.cover" :alt="product.title" />
          </div>
          <div class="gallery__thumbs">
            <button
              v-for="(img, idx) in product.images"
              :key="img"
              type="button"
              :class="{ active: idx === activeImage }"
              @click="activeImage = idx"
            >
              <img :src="img" alt="" />
            </button>
          </div>
        </div>

        <div class="buy">
          <div class="buy__kicker">
            <p class="typo-micro brand">{{ product.brand }} / {{ product.categoryName }}</p>
            <span class="status-tag status-tag--success">可售</span>
          </div>
          <h1 class="typo-h1">{{ product.title }}</h1>
          <p class="buy__code typo-micro">商品编号· {{ product.id.toUpperCase() }}</p>
          <ul class="points">
            <li v-for="p in product.sellingPoints" :key="p">{{ p }}</li>
          </ul>

          <div class="price-row">
            <span class="price">¥{{ displayPrice }}</span>
            <span class="typo-caption">展示价 · 结算以服务端重算为准</span>
          </div>

          <p class="typo-caption stock">
            库存提示：
            <template v-if="matchedSku">
              {{ matchedSku.stockHint > 0 ? `约 ${matchedSku.stockHint} 件` : '暂无库存' }}
            </template>
            <template v-else>请选择规格</template>
            <span class="muted">（实时库存登录后由 MCP 提供）</span>
          </p>

          <div v-for="axis in product.specAxes" :key="axis.name" class="spec-row">
            <span class="typo-caption label">{{ axis.name }}</span>
            <div class="spec-values">
              <button
                v-for="val in axis.values"
                :key="val"
                type="button"
                class="spec-chip"
                :class="{ active: selected[axis.name] === val }"
                @click="selectSpec(axis.name, val)"
              >
                {{ val }}
              </button>
            </div>
          </div>

          <div class="spec-row">
            <span class="typo-caption label">数量</span>
            <el-input-number v-model="quantity" :min="1" :max="99" />
          </div>

          <p v-if="ctaDisabledReason" class="typo-caption warn">{{ ctaDisabledReason }}</p>

          <div class="actions">
            <el-button
              class="btn-action"
              type="warning"
              size="large"
              :loading="adding"
              :disabled="Boolean(ctaDisabledReason)"
              @click="addCart"
            >
              加入购物车
            </el-button>
            <el-button
              type="primary"
              size="large"
              :loading="adding"
              :disabled="Boolean(ctaDisabledReason)"
              @click="buyNow"
            >
              立即结算
            </el-button>
            <el-button class="btn-ai" size="large" :icon="ChatDotRound" @click="askAi">
              问一问这款商品
            </el-button>
          </div>
        </div>
      </div>

      <el-tabs v-model="activeTab" class="tabs">
        <el-tab-pane label="商品详情" name="detail">
          <p>{{ product.description }}</p>
        </el-tab-pane>
        <el-tab-pane label="规格参数" name="specs">
          <el-descriptions :column="1" border>
            <el-descriptions-item
              v-for="row in product.specsTable"
              :key="row.label"
              :label="row.label"
            >
              {{ row.value }}
            </el-descriptions-item>
          </el-descriptions>
        </el-tab-pane>
        <el-tab-pane label="使用说明摘要" name="usage">
          <p>{{ product.usageSummary }}</p>
        </el-tab-pane>
        <el-tab-pane label="评价" name="reviews">
          <p class="typo-caption">评价占位：首期不承诺真实评价体系。</p>
        </el-tab-pane>
      </el-tabs>
    </template>
  </div>
</template>

<style scoped>
.detail-page {
  padding: 18px 0 56px;
}

.crumb {
  margin-bottom: 22px;
}

.hero-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(360px, 0.92fr);
  gap: 28px;
  align-items: start;
}

.gallery {
  padding: 16px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-md);
}

.gallery__label {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
  color: var(--ink-tertiary);
}

.gallery__main {
  aspect-ratio: 1;
  background: var(--bg-muted);
  border: 0;
  border-radius: var(--radius-md);
  overflow: hidden;
}

.gallery__main img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.gallery__thumbs {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}

.gallery__thumbs button {
  width: 64px;
  height: 64px;
  padding: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  overflow: hidden;
  cursor: pointer;
  background: #fff;
}

.gallery__thumbs button.active {
  border-color: var(--ai);
  box-shadow: 0 0 0 3px rgba(16, 151, 142, 0.12);
}

.gallery__thumbs img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.brand {
  margin: 0 0 6px;
}

.buy h1 {
  margin: 0 0 8px;
  font-size: 38px;
  line-height: 1.12;
}

.buy {
  padding: 24px 26px 28px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-left: 4px solid var(--ai);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-sm);
}

.buy__kicker {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.buy__kicker .brand {
  margin: 0;
  color: var(--brand);
}

.buy__code {
  margin: 0 0 18px;
  color: var(--ink-tertiary);
}

.points {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin: 0 0 22px;
  padding: 0;
  color: var(--ink-secondary);
  list-style: none;
}

.points li {
  min-height: 54px;
  padding: 10px;
  background: var(--ai-soft);
  border-left: 3px solid var(--ai);
  font-size: 13px;
  line-height: 1.35;
}

.price-row {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 7px;
  margin-bottom: 10px;
  padding: 14px 0;
  border-top: 1px solid var(--border);
  border-bottom: 1px solid var(--border);
}

.price {
  font-size: 34px;
  font-family: var(--font-mono);
  color: var(--action);
  font-weight: 700;
}

.stock {
  margin: 0 0 16px;
}

.muted {
  color: var(--ink-tertiary);
}

.spec-row {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 12px;
  align-items: center;
  margin-bottom: 14px;
}

.spec-values {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.spec-chip {
  height: 34px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--bg-elevated);
  font-weight: 600;
  cursor: pointer;
}

.spec-chip.active {
  border-color: var(--brand);
  color: var(--brand);
  background: var(--brand-soft);
}

.warn {
  color: var(--warning);
  margin: 0 0 8px;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 16px;
}

.tabs {
  margin-top: 34px;
  padding: 0 12px 24px;
  border-top: 1px solid var(--border);
  border-bottom: 1px solid var(--border);
  background: var(--bg-surface);
}

@media (max-width: 900px) {
  .hero-grid {
    grid-template-columns: 1fr;
  }

  .buy h1 {
    font-size: 30px;
  }

  .actions {
    position: sticky;
    bottom: 0;
    background: var(--bg-surface);
    z-index: 20;
    margin: 18px -26px -28px;
    padding: 12px 16px;
    border-top: 1px solid var(--border);
  }
}

@media (max-width: 560px) {
  .detail-page {
    padding-top: 12px;
  }

  .gallery {
    padding: 10px;
    box-shadow: var(--shadow-sm);
  }

  .buy {
    padding: 18px 16px 22px;
    border-left-width: 5px;
  }

  .points {
    grid-template-columns: 1fr;
  }

  .points li {
    min-height: 0;
  }

  .spec-row {
    grid-template-columns: 52px 1fr;
  }

  .actions :deep(.el-button) {
    flex: 1 1 100%;
  }

  .actions {
    margin-inline: -16px;
    margin-bottom: -22px;
  }
}
</style>
