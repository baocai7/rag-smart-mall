<script setup lang="ts">
/** 商品详情页负责图片、规格选择、数量和购买入口；stockHint 用于前端提示，最终可售与计价仍由交易接口判断。 */
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AsyncState from '@/components/common/AsyncState.vue'
import { fetchCategoryTree, fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import type { CategoryNode, ProductDetail, ProductSku } from '@/types/catalog'
import { sceneForCategoryId } from '@/constants/catalog-media'
import { useAssistantUiStore } from '@/stores/assistantUi'
import { clearBuyNowSku, persistBuyNowSku } from '@/utils/buy-now'
import { displayPrice, findCategory, skuStockHintCopy, specChipLabel } from '@/utils/catalog'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const assistantUi = useAssistantUiStore()
const { addingId, addSku } = useAddToCart()
const activeImage = ref(0)
const quantity = ref(1)
const selected = ref<Record<string, string>>({})
const activeTab = ref<'detail' | 'specs' | 'service' | 'reviews'>('detail')
const tree = ref<CategoryNode[]>([])

const {
  data: product,
  state,
  error,
  execute: load,
} = useAsyncTask(async (signal) => {
  const next = await fetchProductDetail(String(route.params.id), signal)
  activeImage.value = 0
  quantity.value = 1
  const nextSelected: Record<string, string> = {}
  next?.specAxes.forEach((axis) => {
    nextSelected[axis.name] = axis.values[0]
  })
  selected.value = nextSelected
  return next
})

const detail = computed(() => product.value as ProductDetail | null)

/** 有规格轴时要求全部选择项精确匹配 SKU；无规格轴时优先取在售有库存项，再回退第一项。 */
const matchedSku = computed<ProductSku | null>(() => {
  if (!detail.value) return null
  const axes = detail.value.specAxes
  if (!axes.length) {
    return detail.value.skus.find((sku) => sku.onSale && sku.stockHint > 0) || detail.value.skus[0] || null
  }
  if (!axes.every((axis) => selected.value[axis.name])) return null
  return (
    detail.value.skus.find((sku) => axes.every((axis) => sku.specs[axis.name] === selected.value[axis.name])) ||
    null
  )
})

/** 在页面层阻止未选规格、下架或无库存提示的购买动作，不执行库存锁定。 */
const ctaReason = computed(() => {
  if (!detail.value) return '商品不可用'
  if (detail.value.specAxes.length && !matchedSku.value) return '请选择完整规格'
  if (matchedSku.value && !matchedSku.value.onSale) return '该规格不可售'
  if (matchedSku.value && matchedSku.value.stockHint <= 0) return '该规格暂无库存'
  return ''
})

const displayAmount = computed(() => matchedSku.value?.price || detail.value?.price || '')
const categoryHit = computed(() =>
  detail.value ? findCategory(tree.value, detail.value.categoryId) : null,
)
const categoryPath = computed(() =>
  categoryHit.value ? [...categoryHit.value.ancestors, categoryHit.value.node] : [],
)

function categoryLink(id: string) {
  const scene = sceneForCategoryId(id)
  return { path: '/category', query: { categoryId: id, ...(scene ? { scene } : {}) } }
}

watch(
  () => route.params.id,
  () => {
    void load()
  },
  { immediate: true },
)

onMounted(() => {
  void fetchCategoryTree().then((nodes) => {
    tree.value = nodes
  })
})

function bump(delta: number) {
  quantity.value = Math.min(99, Math.max(1, quantity.value + delta))
}

function onQtyInput(event: Event) {
  const value = Number((event.target as HTMLInputElement).value)
  quantity.value = Number.isFinite(value) ? Math.min(99, Math.max(1, Math.round(value))) : 1
}

/** 将当前 SKU 和数量交给公共加购能力；仅本地购物车模式允许游客临时加购提示。 */
async function addCart() {
  if (ctaReason.value) {
    notify.warning(ctaReason.value)
    return
  }
  if (!matchedSku.value || !detail.value) return
  const ok = await addSku(detail.value.id, matchedSku.value.id, quantity.value, detail.value.title)
  if (ok && !auth.isLoggedIn && !runtimeConfig.VITE_USE_REAL_CART_API) {
    notify.info('已加入临时购物车，登录后可合并结算')
  }
}

/** 把商品 ID 和可选问题交给全局抽屉状态，由助手组件加载上下文并处理回答。 */
function askProductAi(question?: string) {
  if (!detail.value) return
  assistantUi.openDrawer({ productId: detail.value.id, question })
}

function openProductAi() {
  askProductAi()
}

function askProductServiceAi() {
  if (!detail.value) return
  askProductAi(`${detail.value.title} 的售后政策是什么？`)
}

/** 先记录待结算 SKU，再加购并只选中该 SKU；准备失败清除标记，游客登录成功后回到结算页。 */
async function buyNow() {
  if (ctaReason.value) {
    notify.warning(ctaReason.value)
    return
  }
  if (!matchedSku.value || !detail.value) return
  const skuId = matchedSku.value.id
  persistBuyNowSku(skuId)
  const ok = await addSku(detail.value.id, skuId, quantity.value, {
    title: detail.value.title,
    silent: true,
  })
  if (!ok) {
    clearBuyNowSku()
    return
  }
  const prepared = await cart.selectOnlySku(skuId)
  if (!prepared) {
    clearBuyNowSku()
    notify.warning('无法准备结算，请稍后再试')
    return
  }
  if (!auth.isLoggedIn) {
    await router.push({ path: '/login', query: { returnUrl: '/checkout' } })
    return
  }
  await router.push('/checkout')
}
</script>

<template>
  <div class="product-page">
    <AsyncState
      class="wrap product-shell"
      :status="state"
      :error="error"
      empty-title="商品不存在或已下架"
      empty-description="公开接口仅返回可售商品，下架商品不可直接访问。"
      @retry="load"
    >
      <template v-if="detail">
        <nav class="category-breadcrumb" aria-label="面包屑">
          <RouterLink to="/">首页</RouterLink>
          <template v-if="categoryPath.length">
            <template v-for="node in categoryPath" :key="node.id">
              <span>/</span>
              <RouterLink :to="categoryLink(node.id)">{{ node.name }}</RouterLink>
            </template>
          </template>
          <template v-else>
            <span>/</span>
            <RouterLink :to="categoryLink(detail.categoryId)">{{ detail.categoryName }}</RouterLink>
          </template>
          <span>/</span>
          <strong>{{ detail.title }}</strong>
        </nav>

        <div class="product-main">
          <div class="product-gallery">
            <div class="product-gallery__stage">
              <img
                :src="detail.images[activeImage] || detail.cover"
                :alt="detail.title"
                width="900"
                height="900"
              />
            </div>
            <div class="product-gallery__thumbs">
              <button
                v-for="(image, index) in detail.images"
                :key="image"
                type="button"
                :class="{ active: index === activeImage }"
                :aria-label="`查看第 ${index + 1} 张图片`"
                @click="activeImage = index"
              >
                <img :src="image" alt="" width="76" height="76" />
              </button>
            </div>
          </div>

          <div class="product-buy">
            <div class="product-tags">
              <span class="tag">可售</span>
              <span class="tag tag--ai">说明书可问 AI</span>
            </div>
            <h1>{{ detail.title }}</h1>
            <p class="caption">{{ detail.brand }} · {{ detail.sellingPoints.join(' · ') }}</p>

            <div class="product-price-card">
              <strong><small>¥</small>{{ displayPrice(displayAmount) }}</strong>
              <span class="caption">展示价 · 结算以服务端重算为准</span>
              <span class="caption product-price-card__stock">
                <template v-if="matchedSku">{{ skuStockHintCopy(matchedSku.stockHint) }}</template>
                <template v-else>请选择规格</template>
              </span>
            </div>

            <div v-for="axis in detail.specAxes" :key="axis.name" class="field">
              <label>{{ axis.name }}</label>
              <div class="chips">
                <button
                  v-for="value in axis.values"
                  :key="value"
                  class="chip"
                  type="button"
                  :class="{ active: selected[axis.name] === value }"
                  @click="selected[axis.name] = value"
                >
                  {{ specChipLabel(detail.specAxes, detail.skus, selected, axis.name, value) }}
                </button>
              </div>
            </div>

            <div class="field">
              <label for="product-qty">数量</label>
              <div class="qty">
                <button type="button" aria-label="减少数量" :disabled="quantity <= 1" @click="bump(-1)">−</button>
                <input id="product-qty" :value="quantity" inputmode="numeric" aria-label="数量" @change="onQtyInput" />
                <button type="button" aria-label="增加数量" :disabled="quantity >= 99" @click="bump(1)">＋</button>
              </div>
            </div>

            <p v-if="ctaReason" class="caption product-warn">{{ ctaReason }}</p>

            <div class="product-actions">
              <button
                class="btn btn--cta btn--lg"
                type="button"
                :disabled="Boolean(ctaReason) || addingId === detail.id"
                @click="addCart"
              >
                加入购物车
              </button>
              <button
                class="btn btn--primary btn--lg"
                type="button"
                :disabled="Boolean(ctaReason) || addingId === detail.id"
                @click="buyNow"
              >
                立即购买
              </button>
            </div>

            <button class="product-ai" type="button" @click="openProductAi">
              <span class="product-ai__mark" aria-hidden="true">AI</span>
              <span>
                <strong>对这个商品有疑问？</strong>
                <small>问保修、问连接、问规格区别——AI 按说明书和知识库回答</small>
              </span>
              <b>问 AI →</b>
            </button>
          </div>
        </div>

        <section class="product-tabs" aria-label="商品资料">
          <div class="tabs" role="tablist">
            <button type="button" role="tab" :class="{ active: activeTab === 'detail' }" @click="activeTab = 'detail'">商品详情</button>
            <button type="button" role="tab" :class="{ active: activeTab === 'specs' }" @click="activeTab = 'specs'">规格参数</button>
            <button type="button" role="tab" :class="{ active: activeTab === 'service' }" @click="activeTab = 'service'">售后政策</button>
            <button type="button" role="tab" :class="{ active: activeTab === 'reviews' }" @click="activeTab = 'reviews'">用户评价（占位）</button>
          </div>
          <div v-if="activeTab === 'detail'" class="product-tabs__panel">
            <p>{{ detail.description }}</p>
            <div v-if="detail.usageSummary" class="product-usage">
              <h3>使用说明</h3>
              <p>{{ detail.usageSummary }}</p>
            </div>
            <img :src="detail.cover" :alt="`${detail.title}细节图`" width="960" height="640" />
          </div>
          <div v-else-if="activeTab === 'specs'" class="product-tabs__panel">
            <table class="spec-table">
              <tbody>
                <tr v-for="row in detail.specsTable" :key="row.label">
                  <th>{{ row.label }}</th>
                  <td>{{ row.value }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else-if="activeTab === 'service'" class="product-tabs__panel">
            <p class="notice notice--info">具体售后条款以入库知识资料为准，AI 问答引用同一来源。本页不编造保修天数。</p>
            <p>可售商品可通过订单申请售后。保修范围、退换货运费与时限以知识库中的商品说明为准。</p>
            <button class="btn btn--ghost" type="button" @click="askProductServiceAi">
              问 AI 查售后政策
            </button>
          </div>
          <div v-else class="product-tabs__panel">
            <div class="empty product-review-empty">
              <div class="empty__icon" aria-hidden="true">
                <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <path d="M21 11.5a8.38 8.38 0 0 1-8.5 8.5 8.5 8.5 0 0 1-3.8-.9L3 21l1.9-5.7a8.5 8.5 0 1 1 16.1-3.8z" />
                </svg>
              </div>
              <h3>评价功能规划中</h3>
              <p>当前版本以 AI 问答承载商品咨询，评价模块将在后续迭代开放。</p>
            </div>
          </div>
        </section>
      </template>
    </AsyncState>
  </div>
</template>
