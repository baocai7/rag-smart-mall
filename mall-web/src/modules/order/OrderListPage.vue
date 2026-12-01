<script setup lang="ts">
/** 先读取当前用户全部订单，再在浏览器按页签筛选并计数；计数只覆盖本次列表返回的记录。 */
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AsyncState from '@/components/common/AsyncState.vue'
import ConfirmActionDialog from '@/components/common/ConfirmActionDialog.vue'
import { cancelOrder, confirmOrder, listOrders } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useAuthStore } from '@/stores/auth'
import type { Order } from '@/types/commerce'
import { formatDateTime } from '@/utils/datetime'
import { formatYuan } from '@/utils/money'
import {
  ORDER_TABS,
  afterSaleTicket,
  afterSaleTypeLabel,
  matchesOrderTab,
  orderHeadExtra,
  orderItemCount,
  orderSpecs,
  orderStateHint,
  orderStateLabel,
  orderTitle,
  parseOrderTab,
  type OrderTab,
} from '@/utils/order'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const { addSku, addingId } = useAddToCart()
const {
  data: orders,
  state,
  error,
  execute: load,
  cancel,
} = useAsyncTask((signal) => listOrders('ALL', signal))

const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)
const tab = computed(() => parseOrderTab(route.query.status))
const visible = computed(() => (orders.value || []).filter((item) => matchesOrderTab(item, tab.value)))
const counts = computed(() => {
  const all = orders.value || []
  return Object.fromEntries(ORDER_TABS.map((item) => [item.key, all.filter((order) => matchesOrderTab(order, item.key)).length])) as Record<OrderTab, number>
})

const pendingCancel = ref<Order | null>(null)
const pendingReceive = ref<Order | null>(null)
const acting = ref(false)
/** 驱动待支付剩余分钟刷新 */
const nowTick = ref(Date.now())
let payTimer: number | undefined

/** 显式读取定时更新的响应式时钟，以触发依赖当前时间的支付剩余提示重新渲染。 */
function headExtra(order: Order) {
  void nowTick.value
  return orderHeadExtra(order)
}

function stateHint(order: Order) {
  void nowTick.value
  return orderStateHint(order)
}

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

function setTab(next: OrderTab) {
  void router.replace({ query: next === 'ALL' ? {} : { status: next } })
}

/** 确认取消后刷新列表，失败保留目标并提示；acting 限制本页同时执行的订单动作。 */
async function confirmCancel() {
  if (!pendingCancel.value || acting.value) return
  acting.value = true
  try {
    await cancelOrder(pendingCancel.value.id)
    notify.success('订单已取消，库存已释放')
    pendingCancel.value = null
    await load()
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '取消失败')
  } finally {
    acting.value = false
  }
}

/** 确认收货成功后清空目标并重载列表，最终可收货状态由接口校验。 */
async function confirmReceive() {
  if (!pendingReceive.value || acting.value) return
  acting.value = true
  try {
    await confirmOrder(pendingReceive.value.id)
    notify.success('已确认收货')
    pendingReceive.value = null
    await load()
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '确认收货失败')
  } finally {
    acting.value = false
  }
}

/** 逐项调用公共加购能力，部分成功也会提示；不会把整单视为原子加购。 */
async function buyAgain(order: Order) {
  let added = 0
  for (const item of order.items) {
    const ok = await addSku(item.productId, item.skuId, item.quantity, { silent: true })
    if (ok) added += 1
  }
  if (added) notify.success('已再次加入购物车')
}

/** 真实订单模式尚未开放售后页签，遇到该 URL 条件时移除筛选。 */
watch(
  [realOrder, tab],
  ([isReal, currentTab]) => {
    if (isReal && currentTab === 'AFTER_SALE') {
      void router.replace({ query: {} })
    }
  },
  { immediate: true },
)

/** 未登录时跳登录页；已登录则加载订单，并每 30 秒驱动待支付文案刷新，不在此处自动关闭订单。 */
onMounted(() => {
  if (!auth.isLoggedIn) {
    void router.replace({ path: '/login', query: { returnUrl: route.fullPath } })
    return
  }
  void load()
  payTimer = window.setInterval(() => {
    nowTick.value = Date.now()
  }, 30_000)
})

/** 取消由 useAsyncTask 管理的列表请求，并清理本页支付提示时钟。 */
onUnmounted(() => {
  cancel()
  if (payTimer !== undefined) window.clearInterval(payTimer)
})
</script>

<template>
  <div class="order-page">
    <div class="account-page-head">
      <div>
        <span class="micro">ORDERS</span>
        <h1>我的订单</h1>
        <p>查看订单进度、物流信息与售后状态。</p>
      </div>
      <div class="account-page-head__actions">
        <RouterLink class="btn btn--ghost btn--sm" to="/assistant?q=我的订单情况">问 AI 查订单</RouterLink>
      </div>
    </div>

    <div class="account-filter-tabs" role="tablist" aria-label="订单状态">
      <button
        v-for="item in ORDER_TABS"
        :key="item.key"
        type="button"
        role="tab"
        :aria-selected="tab === item.key"
        :class="{ active: tab === item.key }"
        :disabled="realOrder && item.key === 'AFTER_SALE'"
        :title="realOrder && item.key === 'AFTER_SALE' ? '售后为 P1，真实订单旁路下未开放' : undefined"
        @click="!(realOrder && item.key === 'AFTER_SALE') && setTab(item.key)"
      >
        {{ item.label }}
        <span v-if="!(realOrder && item.key === 'AFTER_SALE')" class="count">{{ counts[item.key] || 0 }}</span>
        <span v-else class="count">P1</span>
      </button>
    </div>

    <AsyncState
      :status="state"
      :error="error"
      empty-title="还没有订单"
      empty-description="去首页逛逛，或者让 AI 导购帮你挑第一件商品。"
      @retry="load"
    >
      <template #empty>
        <RouterLink class="btn btn--primary" to="/">去逛逛</RouterLink>
      </template>
      <div v-if="visible.length" class="order-list">
        <article v-for="order in visible" :key="order.id" class="order-item">
          <RouterLink :to="`/orders/${order.id}`">
            <div class="order-item__head">
              <span>
                <b>{{ formatDateTime(order.createdAt) }}</b>
                &nbsp;&nbsp;订单号 {{ order.orderNo }}
              </span>
              <span v-if="headExtra(order)" :class="{ tag: order.status === 'PENDING_PAYMENT', 'tag--amber': order.status === 'PENDING_PAYMENT' }">
                {{ headExtra(order) }}
              </span>
            </div>
            <div class="order-item__body">
              <div class="order-product">
                <div v-if="order.items.length > 1" class="order-product__images">
                  <img
                    v-for="item in order.items.slice(0, 3)"
                    :key="item.skuId"
                    :src="item.cover"
                    :alt="item.title"
                    width="66"
                    height="66"
                  />
                </div>
                <img
                  v-else
                  :src="order.items[0]?.cover"
                  :alt="order.items[0]?.title || '订单商品'"
                  width="66"
                  height="66"
                />
                <div class="order-product__copy">
                  <strong>{{ orderTitle(order) }}</strong>
                  <p>
                    {{
                      order.status === 'AFTER_SALE' && afterSaleTypeLabel(order)
                        ? `${afterSaleTypeLabel(order)}申请`
                        : orderSpecs(order)
                    }}
                  </p>
                </div>
              </div>
              <div class="order-item__state">
                <strong>{{ orderStateLabel(order) }}</strong>
                <span>{{ stateHint(order) }}</span>
              </div>
              <div class="order-item__amount">
                <strong>{{ formatYuan(order.payAmount) }}</strong>
                <span v-if="order.status === 'AFTER_SALE'">原路退款</span>
                <span v-else>{{ orderItemCount(order) }} 件 · 在线支付</span>
              </div>
            </div>
          </RouterLink>
          <div class="order-item__actions">
            <button
              v-if="order.status === 'PENDING_PAYMENT'"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="pendingCancel = order"
            >
              取消订单
            </button>
            <RouterLink
              v-if="order.status === 'PENDING_PAYMENT'"
              class="btn btn--cta btn--sm"
              :to="`/pay-result/${order.id}?from=orders`"
            >
              立即付款
            </RouterLink>
            <button
              v-if="!realOrder && order.status === 'SHIPPED'"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="notify.success('已提醒物流更新（演示）')"
            >
              催物流
            </button>
            <RouterLink v-if="order.status === 'SHIPPED'" class="btn btn--primary btn--sm" :to="`/orders/${order.id}`">
              查看物流
            </RouterLink>
            <button
              v-if="order.status === 'SHIPPED'"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="pendingReceive = order"
            >
              确认收货
            </button>
            <button
              v-if="order.status === 'COMPLETED' || order.status === 'CANCELLED'"
              class="btn btn--ghost btn--sm"
              type="button"
              :disabled="addingId === order.items[0]?.productId"
              @click="buyAgain(order)"
            >
              再次购买
            </button>
            <RouterLink
              v-if="!realOrder && (order.status === 'COMPLETED' || order.status === 'PAID' || order.status === 'PICKING' || order.status === 'SHIPPED')"
              class="btn btn--ghost btn--sm"
              :to="`/orders/${order.id}/after-sale`"
            >
              申请售后
            </RouterLink>
            <RouterLink
              v-if="order.status === 'AFTER_SALE' && afterSaleTicket(order)"
              class="btn btn--ghost btn--sm"
              :to="`/assistant?q=${encodeURIComponent(`我的售后单 ${afterSaleTicket(order)} 进度如何`)}`"
            >
              查询售后进度
            </RouterLink>
          </div>
        </article>
      </div>
      <div v-else class="empty order-empty">
        <div class="empty__icon" aria-hidden="true">
          <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4zM3 6h18M16 10a4 4 0 0 1-8 0" />
          </svg>
        </div>
        <h3>这个状态下还没有订单</h3>
        <p>换个筛选看看，或去商店继续逛逛。</p>
        <RouterLink class="btn btn--primary" to="/">去逛逛</RouterLink>
      </div>
    </AsyncState>

    <ConfirmActionDialog
      :model-value="Boolean(pendingCancel)"
      title="取消订单"
      description="确认取消该待支付订单？预占库存将释放，无法继续支付。"
      confirm-text="取消订单"
      danger
      :busy="acting"
      @update:model-value="(open) => { if (!open) pendingCancel = null }"
      @confirm="confirmCancel"
    />
    <ConfirmActionDialog
      :model-value="Boolean(pendingReceive)"
      title="确认收货"
      description="确认已收到商品？确认后订单将标记为已完成。"
      confirm-text="确认收货"
      :busy="acting"
      @update:model-value="(open) => { if (!open) pendingReceive = null }"
      @confirm="confirmReceive"
    />
  </div>
</template>
