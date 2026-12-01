<script setup lang="ts">
/** 商城首页分别加载分类、首页商品和推荐；卡片入口与加购复用公共能力，数据来源由各 API 的接入配置决定。 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AsyncState from '@/components/common/AsyncState.vue'
import { fetchCategoryTree, fetchHomeProducts } from '@/api/domains/catalog/catalog.api'
import { fetchHomeRecommendations, type RecommendItem } from '@/api/domains/recommend/recommend.api'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { CATEGORY_RAIL, CHANNEL_LABEL } from '@/constants/catalog-media'
import { formatRmb } from '@/utils/money'

const { addingId, addProduct } = useAddToCart()
const featureRail = ref<HTMLElement | null>(null)

const {
  data: categoriesData,
  execute: loadCategories,
} = useAsyncTask((signal) => fetchCategoryTree(signal))

const categoryImages: Record<string, string> = {
  '影音娱乐': '/products/speaker.jpg',
  '耳机': '/products/headphones.jpg',
  '办公设备': '/products/keyboard.jpg',
  '智能家居': '/products/lamp.jpg',
  '可穿戴': '/products/smartwatch.jpg',
  '智能穿戴': '/products/smartwatch.jpg',
  '厨房电器': '/products/lamp.jpg',
  '出行户外': '/products/backpack.jpg',
  '数码配件': '/products/earbuds.jpg',
}

/** 按名称包含关系选择本地示例图片；没有命中时使用默认图片，不取分类专属媒体。 */
function getCategoryImage(name: string): string {
  for (const [key, img] of Object.entries(categoryImages)) {
    if (name.includes(key) || key.includes(name)) return img
  }
  return '/products/headphones-silver.jpg'
}

/** 优先展示分类接口的非空结果；加载中、空结果或失败时均回退为本地 CATEGORY_RAIL。 */
const displayCategories = computed(() => {
  if (categoriesData.value && categoriesData.value.length > 0) {
    return categoriesData.value.map((node) => ({
      to: `/category?categoryId=${node.id}`,
      label: node.name,
      image: getCategoryImage(node.name),
    }))
  }
  return CATEGORY_RAIL
})

const {
  data: homeProducts,
  state: productsState,
  execute: loadProducts,
} = useAsyncTask((signal) => fetchHomeProducts(signal))
const {
  data: recommendations,
  state: recommendState,
  error: recommendError,
  execute: loadRecommendations,
} = useAsyncTask((signal) => fetchHomeRecommendations(signal))

const newArrivals = computed(() => {
  // 优先使用首页商品接口结果；这里仅取前 4 件，不自行判断上架时间或接口来源。
  if (homeProducts.value && homeProducts.value.length > 0) {
    return homeProducts.value.slice(0, 4).map(
      (product): RecommendItem => ({
        product,
        reason: product.subtitle || product.categoryName || '最新上架',
        channel: 'NEW',
      }),
    )
  }
  const fromChannel = (recommendations.value || []).filter((item) => item.channel === 'NEW')
  if (fromChannel.length) return fromChannel
  return []
})

const selected = computed(() => recommendations.value || [])
/** 新品区有商品即展示；请求结束且无商品时显示空态，此处不单独呈现首页商品查询错误。 */
const featureStatus = computed(() => {
  if (newArrivals.value.length) return 'success'
  if (productsState.value === 'loading' || recommendState.value === 'loading') return 'loading'
  return 'empty'
})

/** 三个区域独立发起异步请求，互不等待；各区域状态由各自 useAsyncTask 管理。 */
onMounted(() => {
  void loadCategories()
  void loadProducts()
  void loadRecommendations()
})

function scrollRail(step: number) {
  featureRail.value?.scrollBy({ left: step * 382, behavior: 'smooth' })
}
</script>

<template>
  <div>
    <section class="store-intro">
      <div class="wrap">
        <div class="store-intro__top">
          <h1><strong>智购商店。</strong><span>选得更好，也更明白。</span></h1>
          <div class="store-help">
            <div>
              <strong>选不准？问问 AI 导购。</strong>
              <RouterLink to="/assistant?mode=guide">开始一对一选购 <span aria-hidden="true">↗</span></RouterLink>
            </div>
            <div>
              <strong>想查看购买进度？</strong>
              <RouterLink to="/orders">前往我的订单 <span aria-hidden="true">↗</span></RouterLink>
            </div>
          </div>
        </div>

        <nav class="store-category-rail" aria-label="商品分类">
          <RouterLink v-for="item in displayCategories" :key="item.label" :to="item.to">
            <span><img :src="item.image" :alt="''" width="132" height="92" /></span>
            <strong>{{ item.label }}</strong>
          </RouterLink>
        </nav>
      </div>
    </section>

    <section class="store-section store-section--gray">
      <div class="wrap">
        <div class="store-section__head">
          <h2><strong>上新了。</strong><span>认识几件值得关注的新朋友。</span></h2>
          <div class="rail-controls">
            <button type="button" aria-label="查看上一组新品" @click="scrollRail(-1)">‹</button>
            <button type="button" aria-label="查看下一组新品" @click="scrollRail(1)">›</button>
          </div>
        </div>
        <AsyncState :status="featureStatus" empty-title="暂无新品">
          <div ref="featureRail" class="store-feature-rail">
            <RouterLink
              v-for="(item, index) in newArrivals"
              :key="item.product.id"
              class="feature-card"
              :class="index === 1 ? 'feature-card--dark' : 'feature-card--light'"
              :to="`/product/${item.product.id}`"
            >
              <div class="feature-card__copy">
                <span>{{ CHANNEL_LABEL[item.channel] }}</span>
                <h3>{{ item.product.title }}</h3>
                <p>{{ item.reason }}</p>
                <small>{{ formatRmb(item.product.price) }}</small>
              </div>
              <img :src="item.product.cover || '/products/headphones-silver.jpg'" :alt="item.product.title" width="382" height="272" />
            </RouterLink>
          </div>
        </AsyncState>
      </div>
    </section>

    <section class="store-section">
      <div class="wrap">
        <div class="store-section__head">
          <h2><strong>为你精选。</strong><span>依据热门、新品与当前场景推荐。</span></h2>
          <RouterLink class="store-more" to="/category">查看全部 <span aria-hidden="true">›</span></RouterLink>
        </div>
        <AsyncState
          :status="recommendState"
          :error="recommendError"
          empty-title="暂无推荐"
          empty-description="推荐只来自热门、新品、场景或当前导购，不会使用协同过滤。"
          @retry="loadRecommendations"
        >
          <div class="store-product-rail">
            <article v-for="item in selected" :key="item.product.id" class="store-product-card">
              <RouterLink class="store-product-card__media" :to="`/product/${item.product.id}`">
                <img :src="item.product.cover || '/products/headphones-silver.jpg'" :alt="item.product.title" width="274" height="286" loading="lazy" />
              </RouterLink>
              <div class="store-product-card__body">
                <span>{{ CHANNEL_LABEL[item.channel] }}</span>
                <h3><RouterLink :to="`/product/${item.product.id}`">{{ item.product.title }}</RouterLink></h3>
                <p>{{ item.reason }}</p>
                <div>
                  <strong>{{ formatRmb(item.product.price) }}</strong>
                  <button
                    class="add-cart"
                    type="button"
                    :disabled="addingId === item.product.id || !item.product.onSale"
                    :aria-label="`将${item.product.title}加入购物车`"
                    title="加入购物车"
                    @click="addProduct(item.product)"
                  />
                </div>
              </div>
            </article>
          </div>
        </AsyncState>
      </div>
    </section>

    <section class="store-section store-section--gray">
      <div class="wrap">
        <div class="store-section__head">
          <h2><strong>智购的不同。</strong><span>每一次推荐，都把理由说清楚。</span></h2>
        </div>
        <div class="store-benefit-rail">
          <RouterLink to="/assistant?mode=guide">
            <span class="benefit-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24"><path d="M20 11.5a7.5 7.5 0 0 1-7.5 7.5H8l-4 2 1.3-3.8A7.5 7.5 0 1 1 20 11.5Z" /><path d="M9 11.5h.01M12 11.5h.01M15 11.5h.01" /></svg>
            </span>
            <h3>先问清需求，<br />再给出三款建议。</h3>
            <p>预算、场景与偏好缺一不可。</p>
            <b>进一步了解 <span aria-hidden="true">›</span></b>
          </RouterLink>
          <RouterLink to="/assistant">
            <span class="benefit-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24"><path d="M6 3.5h8l4 4V20a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4.5a1 1 0 0 1 1-1Z" /><path d="M14 3.5V8h4M8 13l2 2 5-5" /></svg>
            </span>
            <h3>商品资料可追溯，<br />回答有出处。</h3>
            <p>说明书、参数与售后政策均可查证。</p>
            <b>查看示例 <span aria-hidden="true">›</span></b>
          </RouterLink>
          <RouterLink to="/cart">
            <span class="benefit-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24"><path d="M4 5h2l1.4 10.1a2 2 0 0 0 2 1.7h7.9a2 2 0 0 0 1.9-1.4L21 8H7" /><circle cx="10" cy="20" r="1.2" /><circle cx="18" cy="20" r="1.2" /><path d="M12 3v4M10 5h4" /></svg>
            </span>
            <h3>价格与库存，<br />提交前再次确认。</h3>
            <p>减少过期信息带来的购买落差。</p>
            <b>查看购物车 <span aria-hidden="true">›</span></b>
          </RouterLink>
        </div>
      </div>
    </section>

    <section class="ai-store-band">
      <div class="wrap ai-store-band__inner">
        <div>
          <span>AI 导购</span>
          <h2>不知道买哪款？<br />把使用场景告诉我。</h2>
          <p>几轮简单对话，得到有依据、可比较的三款推荐。</p>
          <div class="ai-store-band__actions">
            <RouterLink class="btn btn--cta" to="/assistant?mode=guide">开始选购</RouterLink>
            <RouterLink to="/assistant">看看它如何工作 <span aria-hidden="true">›</span></RouterLink>
          </div>
        </div>
        <img src="/products/headphones-silver.jpg" alt="用于 AI 导购推荐示例的银色头戴耳机" width="720" height="530" />
      </div>
    </section>
  </div>
</template>
