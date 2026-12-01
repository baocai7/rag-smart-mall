<script setup lang="ts">
/**
 * AccountPage：个人中心首页组件。
 * 展示当前登录用户的账户概览、各状态订单统计与最近一笔订单、常用服务入口、AI 导购显式偏好及默认收货地址。
 */
import { computed, onMounted, onUnmounted } from 'vue'
import { RouterLink } from 'vue-router'
import AsyncState from '@/components/common/AsyncState.vue'
import { listAddresses } from '@/api/domains/account/account.api'
import { listOrders } from '@/api/domains/order/order.api'
import { runtimeConfig } from '@/app/runtime-config'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useAuthStore } from '@/stores/auth'
import { calculateProfileCompleteness, greetingByHour } from '@/utils/account'
import { listAssistantSessions, seedDemoSessionsIfEmpty } from '@/utils/assistant-sessions'
import { formatYuan } from '@/utils/money'
import { orderStateHint, orderStateLabel } from '@/utils/order'
import { isGuideMemoryEnabled, readPrivacyPrefs } from '@/utils/privacy'
import { formatRegionLabel } from '@/utils/regions'
import type { Order } from '@/types/commerce'

const auth = useAuthStore()
const greeting = greetingByHour()
/** 是否启用了真实订单旁路 API */
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)

/** 异步加载用户全部订单列表 */
const {
  data: orders,
  state: orderState,
  error: orderError,
  execute: loadOrders,
  cancel: cancelOrders,
} = useAsyncTask((signal) => listOrders('ALL', signal))
/** 异步加载用户收货地址列表 */
const {
  data: addresses,
  execute: loadAddresses,
  cancel: cancelAddresses,
} = useAsyncTask((signal) => listAddresses(signal))

/** 计算当前用户展示名称，默认兜底为“同学” */
const displayName = computed(() => auth.user?.displayName || '同学')
/** 提取展示名称首字符用于文字头像展示 */
const avatarText = computed(() => displayName.value.slice(0, 1))
/** 计算账户资料完整度百分比 */
const profileCompleteness = computed(() =>
  calculateProfileCompleteness(auth.user, {
    hasAddress: Boolean(addresses.value && addresses.value.length > 0),
  }),
)
/** 统计待付款订单数量 */
const pendingPay = computed(() => (orders.value || []).filter((item) => item.status === 'PENDING_PAYMENT').length)
/** 统计待发货（已付款或拣货中）订单数量 */
const pendingShip = computed(() => (orders.value || []).filter((item) => item.status === 'PAID' || item.status === 'PICKING').length)
/** 统计待收货订单数量 */
const pendingReceive = computed(() => (orders.value || []).filter((item) => item.status === 'SHIPPED').length)
/** 统计售后中订单数量 */
const afterSale = computed(() => (orders.value || []).filter((item) => item.status === 'AFTER_SALE').length)
/** 获取最近一笔订单 */
const latest = computed(() => (orders.value || [])[0] as Order | undefined)
/** 根据最近订单状态决定快捷操作按钮文案 */
const recentOrderAction = computed(() => (latest.value?.status === 'SHIPPED' ? '查看物流' : '查看详情'))
/** 获取默认收货地址，无默认标记时回退为第一条地址 */
const defaultAddress = computed(() => (addresses.value || []).find((item) => item.isDefault) || (addresses.value || [])[0])
/** 读取当前用户的 AI 会话记录，若为空则注入演示会话 */
const userSessions = computed(() => {
  let list = listAssistantSessions(auth.user?.id)
  if (!list.length) {
    list = seedDemoSessionsIfEmpty(auth.user?.id)
  }
  return list
})
/** 查找最近一次 AI 导购会话 */
const latestGuide = computed(() => userSessions.value.find((item) => item.kind === 'GUIDE'))
/** 在开启导购偏好记忆时，提取最近导购会话的前 5 个偏好标签 */
const preferenceTags = computed(() => {
  if (!isGuideMemoryEnabled(auth.user?.id)) return [] as string[]
  return latestGuide.value?.preferenceTags?.filter(Boolean).slice(0, 5) || []
})
/** 统计当前用户的 AI 会话总数 */
const sessionCount = computed(() => userSessions.value.length)
/** 读取登录保护开关并生成状态提示文案 */
const loginProtectLabel = computed(() =>
  readPrivacyPrefs(auth.user?.id).loginProtect ? '登录保护已开启' : '登录保护已关闭',
)

/** 组件挂载后并发拉取订单和收货地址数据 */
onMounted(() => {
  void loadOrders()
  void loadAddresses()
})

/** 组件卸载时取消尚未完成的异步请求 */
onUnmounted(() => {
  cancelOrders()
  cancelAddresses()
})
</script>

<template>
  <section class="account-overview" aria-label="账户概览">
    <div class="account-user">
      <div class="account-user__avatar" aria-hidden="true">{{ avatarText }}</div>
      <div class="account-user__copy">
        <p class="account-user__hello">{{ greeting }}，{{ displayName }}</p>
        <div class="account-user__meta">
          <span>普通会员</span>
          <i></i>
          <span>资料完整度 {{ profileCompleteness }}%</span>
        </div>
      </div>
      <RouterLink class="account-user__edit" to="/account/privacy?section=profile">编辑资料</RouterLink>
    </div>
    <div class="account-assets" aria-label="账户资产">
      <span class="is-planned" title="规划中，未开放"><strong>规划中</strong><small>优惠券</small></span>
      <span class="is-planned" title="规划中，未开放"><strong>规划中</strong><small>积分</small></span>
      <span class="is-planned" title="规划中，未开放"><strong>规划中</strong><small>收藏商品</small></span>
      <RouterLink to="/account/sessions"><strong>{{ sessionCount }}</strong><small>AI 会话记录</small></RouterLink>
    </div>
  </section>

  <section class="account-block account-orders">
    <div class="account-block__head">
      <div>
        <p class="micro">ORDERS</p>
        <h1>我的订单</h1>
      </div>
      <RouterLink to="/orders">全部订单 <span aria-hidden="true">→</span></RouterLink>
    </div>
    <div class="order-statuses">
      <RouterLink to="/orders?status=PENDING_PAYMENT">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 2l1.5 3h9L18 2M5 5h14l-1 16H6L5 5Z" /><path d="M9 9v2a3 3 0 0 0 6 0V9" /></svg>
          <b v-if="pendingPay">{{ pendingPay }}</b>
        </span>
        <span>待付款</span>
      </RouterLink>
      <RouterLink to="/orders?status=PAID">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h11v10H3zM14 10h4l3 3v4h-7z" /><circle cx="7" cy="18" r="2" /><circle cx="18" cy="18" r="2" /></svg>
          <b v-if="pendingShip">{{ pendingShip }}</b>
        </span>
        <span>待发货</span>
      </RouterLink>
      <RouterLink to="/orders?status=SHIPPED">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7l8-4 8 4-8 4-8-4Z" /><path d="M4 7v10l8 4 8-4V7M12 11v10" /></svg>
          <b v-if="pendingReceive">{{ pendingReceive }}</b>
        </span>
        <span>待收货</span>
      </RouterLink>
      <RouterLink to="/orders?status=COMPLETED">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 15a4 4 0 0 1-4 4H8l-5 3 1.7-5A8 8 0 1 1 21 15Z" /></svg>
        </span>
        <span>待评价</span>
      </RouterLink>
      <RouterLink v-if="!realOrder" to="/orders?status=AFTER_SALE">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5M12 7v5l3 2" /></svg>
          <b v-if="afterSale">{{ afterSale }}</b>
        </span>
        <span>退款 / 售后</span>
      </RouterLink>
      <span v-else class="is-planned" title="售后为 P1，真实订单旁路下未开放">
        <span class="order-statuses__icon">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5M12 7v5l3 2" /></svg>
        </span>
        <span>售后 P1</span>
      </span>
    </div>
    <AsyncState
      :status="orderState"
      :error="orderError"
      empty-title="还没有订单"
      empty-description="去首页逛逛，或者让 AI 导购帮你挑第一件商品。"
      @retry="loadOrders"
    >
      <template #empty>
        <RouterLink class="btn btn--primary" to="/">去逛逛</RouterLink>
      </template>
      <div v-if="latest" class="recent-order">
        <img :src="latest.items[0]?.cover" :alt="latest.items[0]?.title || '最近订单'" width="74" height="74" />
        <div class="recent-order__info">
          <span class="caption">订单号 {{ latest.orderNo }}</span>
          <strong>{{ latest.items[0]?.title || '订单商品' }}</strong>
          <span class="caption">{{ latest.items[0]?.specsText }} · 数量 {{ latest.items[0]?.quantity }}</span>
        </div>
        <div class="recent-order__status">
          <strong>{{ orderStateLabel(latest) }}</strong>
          <span>{{ orderStateHint(latest) }}</span>
        </div>
        <div class="recent-order__price">
          <strong>{{ formatYuan(latest.payAmount) }}</strong>
          <RouterLink class="btn btn--ghost btn--sm" :to="`/orders/${latest.id}`">{{ recentOrderAction }}</RouterLink>
        </div>
      </div>
      <p v-else class="recent-order__empty">登录后可在这里看到最近一笔订单。</p>
    </AsyncState>
  </section>

  <div class="account-dashboard-grid">
    <section class="account-block account-services">
      <div class="account-block__head">
        <div>
          <p class="micro">SERVICES</p>
          <h2>常用服务</h2>
        </div>
      </div>
      <div class="service-grid">
        <RouterLink to="/account/addresses">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z" /><circle cx="12" cy="10" r="2" /></svg>
          <span><strong>收货地址</strong><small>{{ (addresses || []).length }} 个地址</small></span>
        </RouterLink>
        <RouterLink to="/account/sessions">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 15a4 4 0 0 1-4 4H8l-5 3 1.7-5A8 8 0 1 1 21 15Z" /></svg>
          <span><strong>AI 会话记录</strong><small>{{ sessionCount ? `${sessionCount} 条` : '本机记录' }}</small></span>
        </RouterLink>
        <RouterLink v-if="!realOrder" to="/orders?status=AFTER_SALE">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5" /></svg>
          <span><strong>退款与售后</strong><small>{{ afterSale ? `${afterSale} 单处理中` : '暂无售后' }}</small></span>
        </RouterLink>
        <span v-else class="is-planned" title="售后为 P1，真实订单旁路下未开放">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5" /></svg>
          <span><strong>退款与售后</strong><small>P1 · 尚未开放</small></span>
        </span>
        <RouterLink to="/account/privacy">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" /></svg>
          <span><strong>账号与安全</strong><small>{{ loginProtectLabel }}</small></span>
        </RouterLink>
      </div>
    </section>

    <section class="account-block account-preference">
      <div class="account-block__head">
        <div>
          <p class="micro">GUIDE CONTEXT</p>
          <h2>AI 导购偏好</h2>
        </div>
        <RouterLink to="/assistant?mode=guide">去调整</RouterLink>
      </div>
      <div v-if="preferenceTags.length" class="preference-tags">
        <span v-for="tag in preferenceTags" :key="tag">{{ tag }}</span>
      </div>
      <p v-else class="recent-order__empty">暂无显式偏好。在导购对话里说明场景或预算后，会显示在这里。</p>
      <p v-if="preferenceTags.length">以上来自你在 AI 导购对话中的显式描述，仅用于本次导购上下文，不采集浏览行为。</p>
      <RouterLink
        class="preference-cta"
        :to="latestGuide
          ? { path: '/assistant', query: { mode: 'guide', session: latestGuide.id } }
          : { path: '/assistant', query: { mode: 'guide' } }"
      >
        {{ latestGuide ? `继续上次导购：${latestGuide.title}` : '继续导购' }}
        <span aria-hidden="true">→</span>
      </RouterLink>
    </section>
  </div>

  <section class="account-block account-address">
    <div class="account-block__head">
      <div>
        <p class="micro">DELIVERY</p>
        <h2>默认收货地址</h2>
      </div>
      <RouterLink to="/account/addresses">管理地址 <span aria-hidden="true">→</span></RouterLink>
    </div>
    <div v-if="defaultAddress" class="address-summary">
      <div>
        <strong>{{ defaultAddress.receiverMasked }}&nbsp;&nbsp;{{ defaultAddress.phoneMasked }}</strong>
        <p>{{ formatRegionLabel(defaultAddress) }} {{ defaultAddress.detailMasked }}</p>
      </div>
      <span class="tag tag--green">默认</span>
    </div>
    <p v-else class="recent-order__empty">还没有收货地址，去添加一个。</p>
  </section>
</template>
