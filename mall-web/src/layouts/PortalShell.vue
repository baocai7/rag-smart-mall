<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ChatDotRound, Close, Search, ShoppingCart, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { useCartBadgeStore } from '@/stores/cartBadge'
import { useCartStore } from '@/stores/cart'
import DegradedBanner from '@/components/common/DegradedBanner.vue'
import AssistantDrawer from '@/components/ai/AssistantDrawer.vue'
import { useAssistantUiStore } from '@/stores/assistantUi'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cartBadge = useCartBadgeStore()
const cart = useCartStore()
const assistantUi = useAssistantUiStore()

onMounted(() => {
  cart.load().catch(() => undefined)
})

function openAi() {
  if (route.path.startsWith('/product/')) {
    assistantUi.openDrawer({ productId: String(route.params.id) })
    return
  }
  router.push('/assistant')
}

const keyword = ref('')
const noticeVisible = ref(true)

const accountLabel = computed(() =>
  auth.isLoggedIn ? auth.user?.displayName || '我的' : '登录',
)

function onSearch() {
  const q = keyword.value.trim()
  router.push({ path: '/search', query: q ? { q } : {} })
}

function goHome() {
  router.push('/')
}

function goAccount() {
  if (auth.isLoggedIn) {
    router.push('/account')
  } else {
    router.push({ path: '/login', query: { returnUrl: route.fullPath } })
  }
}
</script>

<template>
  <div class="portal-shell bg-atmosphere">
    <header class="portal-nav">
      <div class="portal-nav__meta page-container typo-micro">
        <span>AI 导购·让每次选择都有依据</span>
        <span class="portal-nav__meta-status"><i /> 商品资料库已更新</span>
      </div>
      <div class="portal-nav__inner page-container">
        <button class="brand" type="button" @click="goHome">
          <span class="brand__signal" aria-hidden="true" />
          <span class="brand__mark">智购</span>
          <span class="brand__sub typo-micro">智能商城</span>
        </button>

        <div class="portal-nav__search">
          <el-input
            v-model="keyword"
            class="search-input"
            placeholder="搜索商品、品牌或型号"
            clearable
            @keyup.enter="onSearch"
          />
          <el-button class="btn-brand search-btn" aria-label="搜索" title="搜索" @click="onSearch">
            <el-icon><Search /></el-icon>
            <span>搜索</span>
          </el-button>
        </div>

        <nav class="portal-nav__actions" aria-label="主导航">
          <el-button
            text
            class="nav-text"
            aria-label="分类"
            title="分类"
            @click="router.push('/category')"
          >
            分类
          </el-button>
          <el-button
            class="btn-ai"
            :icon="ChatDotRound"
            aria-label="问 AI"
            title="问 AI"
            @click="openAi"
          >
            问 AI
          </el-button>
          <el-badge
            :value="cartBadge.count"
            :hidden="cartBadge.count === 0"
            :max="99"
            class="cart-badge"
          >
            <el-button
              :icon="ShoppingCart"
              aria-label="购物车"
              title="购物车"
              @click="router.push('/cart')"
            >
              购物车
            </el-button>
          </el-badge>
          <el-button
            :icon="User"
            :aria-label="accountLabel"
            :title="accountLabel"
            @click="goAccount"
          >
            {{ accountLabel }}
          </el-button>
        </nav>
      </div>
    </header>

    <DegradedBanner
      v-if="noticeVisible"
      message="演示环境：展示价格仅供参考，最终金额以结算为准；AI 回答会标注来源。"
      type="info"
    />
    <button
      v-if="noticeVisible"
      class="notice-dismiss"
      type="button"
      aria-label="关闭提示"
      title="关闭提示"
      @click="noticeVisible = false"
    >
      <el-icon><Close /></el-icon>
    </button>

    <main class="portal-main">
      <RouterView />
    </main>

    <footer class="portal-footer">
      <div class="page-container portal-footer__inner">
        <div class="portal-footer__brand">
          <strong>智购</strong>
          <span class="typo-micro">AI 智能商城</span>
          <p class="typo-caption">基于 Spring AI × Elasticsearch 的 RAG 智能购物</p>
        </div>
        <div class="portal-footer__signal">
          <span class="typo-micro">智能导购</span>
          <b>有依据地买</b>
          <span class="typo-caption">商品、来源、订单状态都可追溯</span>
        </div>
        <div class="portal-footer__links typo-caption">
          <a href="#about">关于</a>
          <a href="#help">帮助</a>
          <a href="#policy">售后政策</a>
          <span class="typo-micro">演示项目</span>
        </div>
      </div>
    </footer>

    <button
      v-if="
        route.path !== '/' &&
        route.path !== '/assistant' &&
        route.path !== '/cart' &&
        route.path !== '/checkout'
      "
      class="ai-fab"
      type="button"
      aria-label="打开 AI 助手"
      title="打开 AI 助手"
      @click="openAi"
    >
      <el-icon :size="22"><ChatDotRound /></el-icon>
    </button>

    <AssistantDrawer />
  </div>
</template>

<style scoped>
.portal-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.portal-nav {
  position: sticky;
  top: 0;
  z-index: 100;
  min-height: var(--portal-nav-h);
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border);
  box-shadow: 0 5px 20px rgba(24, 37, 43, 0.06);
}

.portal-nav__meta {
  min-height: 26px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--border-light);
  color: var(--ink-tertiary);
}

.portal-nav__meta-status {
  color: var(--brand);
}

.portal-nav__meta-status i {
  display: inline-block;
  width: 6px;
  height: 6px;
  margin-right: 5px;
  border-radius: 50%;
  background: var(--ai);
  box-shadow: 0 0 0 3px var(--ai-soft);
}

.portal-nav__inner {
  min-height: calc(var(--portal-nav-h) - 26px);
  display: grid;
  grid-template-columns: auto minmax(220px, 1fr) auto;
  align-items: center;
  gap: 16px;
  padding-block: 12px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  border: 0;
  background: transparent;
  cursor: pointer;
  padding: 0;
}

.brand__signal {
  width: 6px;
  height: 28px;
  background: var(--action);
  border-radius: 4px;
}

.brand__mark {
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 800;
  color: var(--ink);
  letter-spacing: 0;
  line-height: 1;
}

.brand__sub {
  color: var(--ink-tertiary);
  margin-top: 2px;
}

.portal-nav__search {
  display: flex;
  align-items: stretch;
  width: min(100%, 560px);
  max-width: 560px;
}

.portal-nav__search :deep(.el-input__wrapper) {
  border-radius: 8px 0 0 8px !important;
  box-shadow: 0 0 0 1px var(--border) inset !important;
}

.search-btn {
  border-radius: 0 8px 8px 0 !important;
  margin-left: -1px;
  height: auto;
  min-width: 86px;
  gap: 6px;
}

.portal-nav__actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.nav-text {
  font-weight: 700 !important;
}

.portal-nav__actions :deep(.el-button) {
  border-width: 1px;
}

.cart-badge :deep(.el-badge__content) {
  background: var(--action);
  color: #fff;
  border: 1px solid #fff;
  border-radius: 6px;
  font-family: var(--font-sans);
  font-weight: 700;
}

.notice-dismiss {
  align-self: flex-end;
  display: grid;
  width: 32px;
  height: 32px;
  place-items: center;
  margin: 4px max(16px, calc((100% - var(--content-max)) / 2)) 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--ink-tertiary);
  cursor: pointer;
}

.notice-dismiss:hover {
  color: var(--ink);
  background: var(--bg-muted);
}

.portal-main {
  flex: 1;
  padding-bottom: var(--space-5);
}

.portal-footer {
  margin-top: auto;
  background: var(--brand-deep);
  color: #fff;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.portal-footer__inner {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 32px 0 36px;
  flex-wrap: wrap;
}

.portal-footer__brand strong {
  font-family: var(--font-display);
  font-size: 28px;
  margin-right: 10px;
}

.portal-footer__brand p {
  margin: 8px 0 0;
  color: rgba(255, 255, 255, 0.65);
}

.portal-footer__signal {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 220px;
}

.portal-footer__signal .typo-micro {
  color: rgba(255, 255, 255, 0.55);
  font-family: var(--font-mono);
}

.portal-footer__signal b {
  font-size: 18px;
}

.portal-footer__signal .typo-caption {
  color: rgba(255, 255, 255, 0.62);
}

.portal-footer__links {
  display: flex;
  gap: 18px;
  align-items: center;
  color: rgba(255, 255, 255, 0.7);
}

.portal-footer__links a {
  color: #fff;
}

.portal-footer__links a:hover {
  color: #fff;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.ai-fab {
  position: fixed;
  right: 24px;
  bottom: 24px;
  width: 52px;
  height: 52px;
  border: 0;
  border-radius: var(--radius-lg);
  background: var(--ai);
  color: #fff;
  box-shadow: var(--shadow-hard);
  cursor: pointer;
  display: grid;
  place-items: center;
}

.ai-fab:hover {
  background: var(--ai-hover);
}

.ai-fab:active {
  transform: translateY(1px);
  box-shadow: var(--shadow-sm);
}

@media (max-width: 900px) {
  .portal-nav__meta {
    min-height: 22px;
    font-size: 10px;
  }

  .portal-nav__inner {
    grid-template-columns: 1fr auto;
    grid-template-rows: auto auto;
  }

  .portal-nav__search {
    grid-column: 1 / -1;
    max-width: none;
    order: 3;
  }

  .brand__sub {
    display: none;
  }

  .portal-nav__actions :deep(.el-button span:not(.el-icon)) {
    display: none;
  }

  .portal-nav__actions :deep(.el-button) {
    min-width: 40px;
    padding-inline: 8px;
  }
}

@media (max-width: 560px) {
  .portal-nav__inner {
    gap: 10px;
    padding-block: 10px;
  }

  .brand__mark {
    font-size: 24px;
  }

  .portal-nav__search {
    width: 100%;
  }

  .search-btn {
    min-width: 66px;
  }

  .portal-footer__signal {
    display: none;
  }

  .portal-footer__links {
    width: 100%;
    justify-content: space-between;
    gap: 8px;
  }

  .ai-fab {
    right: 14px;
    bottom: 14px;
    width: 48px;
    height: 48px;
  }
}
</style>
