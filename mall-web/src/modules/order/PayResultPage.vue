<script setup lang="ts">
/** 读取订单状态并显式发起模拟支付，不对接真实支付渠道；兼容真实建单与订单域开关不同步时的 history.state 快照。 */
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import ErrorState from '@/components/common/ErrorState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { getOrder, mockPayOrder } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import type { Order } from '@/types/commerce'
import { formatYuan } from '@/utils/money'

type ResultKind = 'pending' | 'success' | 'failed' | 'duplicate' | 'cancelled' | 'missing'

const isDev = import.meta.env.DEV
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const loading = ref(true)
const paying = ref(false)
const order = ref<Order | null>(null)
const kind = ref<ResultKind>('pending')
const payError = ref('')

const orderId = computed(() => String(route.params.id || ''))
const fromCheckout = computed(() => route.query.from === 'checkout')
const realCheckout = computed(() => runtimeConfig.VITE_USE_REAL_CHECKOUT_API)
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)
const assistantQuery = computed(() =>
  order.value ? `/assistant?q=${encodeURIComponent(`我的订单 ${order.value.orderNo} 到哪了`)}` : '/assistant',
)
const heading = computed(() => {
  switch (kind.value) {
    case 'success':
      return '支付成功'
    case 'duplicate':
      return '该订单已支付'
    case 'cancelled':
      return '订单已取消'
    case 'failed':
      return '支付未完成'
    default:
      return '待支付'
  }
})
const copy = computed(() => {
  if (kind.value === 'success') return '仓库已开始备货，发货后你会收到通知。'
  if (kind.value === 'duplicate') return '检测到重复支付请求，已被幂等保护拦截，未产生二次扣款。'
  if (kind.value === 'cancelled') return '该订单已关闭，库存已释放，无法继续支付。'
  if (kind.value === 'failed') {
    return payError.value || '模拟支付渠道返回失败，订单仍处于待支付状态。订单保留 30 分钟，期间可重新支付，不会重复扣款。'
  }
  return '提交订单后不会自动扣款。确认无误后再发起模拟支付，订单保留 30 分钟。'
})
const realCheckoutNotice = computed(() => {
  if (!realCheckout.value || realOrder.value) return ''
  return '真实建单已完成；请开启 VITE_USE_REAL_ORDER_API 以拉取订单详情并模拟支付，否则刷新本页可能无法再次恢复订单。'
})
const canPay = computed(() => kind.value === 'pending' || kind.value === 'failed')

/** 把订单状态映射为页面结果；除待支付和取消外均视作已支付，replay 决定是否显示重复支付提示。 */
function kindFromOrder(current: Order, replay = false): ResultKind {
  if (current.status === 'PENDING_PAYMENT') return 'pending'
  if (current.status === 'CANCELLED') return 'cancelled'
  return replay ? 'duplicate' : 'success'
}

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

/** 仅采用 history.state 中 ID 与当前路由一致的订单；这是结算传入的快照，不保证刷新后仍是最新状态。 */
function readCheckoutStateOrder(): Order | null {
  const state = window.history.state as { order?: Order } | null
  const candidate = state?.order
  if (!candidate || String(candidate.id) !== orderId.value) return null
  return candidate
}

/** 优先按接入模式读取订单；真实建单但订单域未接入时只接受结算快照，不向 Mock 查询真实订单。 */
async function load() {
  if (!auth.isLoggedIn) {
    await router.replace({ path: '/login', query: { returnUrl: route.fullPath } })
    return
  }
  loading.value = true
  payError.value = ''
  try {
    // 真实建单但订单域仍由 MSW 模拟时，本地库看不到服务端创建的订单。
    if (realCheckout.value && !realOrder.value) {
      const fromState = fromCheckout.value ? readCheckoutStateOrder() : null
      if (fromState) {
        order.value = fromState
        kind.value = kindFromOrder(fromState)
        return
      }
      order.value = null
      kind.value = 'missing'
      payError.value = '订单详情需开启 VITE_USE_REAL_ORDER_API，或从结算页重新提交后查看。'
      return
    }

    const current = await getOrder(orderId.value)
    order.value = current
    if (!current) {
      kind.value = 'missing'
      return
    }
    kind.value = kindFromOrder(current)
  } catch (caught) {
    const error = asApiError(caught)
    const fromState = fromCheckout.value ? readCheckoutStateOrder() : null
    if (fromState) {
      order.value = fromState
      kind.value = kindFromOrder(fromState)
      return
    }
    order.value = null
    kind.value = 'missing'
    payError.value = error?.message || '订单不存在'
  } finally {
    loading.value = false
  }
}

/** 支付失败保持可重试状态；遇到 409 再查询订单，若已支付则转为重复支付展示，不据此证明真实渠道幂等。 */
async function pay(succeed: boolean) {
  if (!order.value || paying.value) return
  if (order.value.status === 'CANCELLED') {
    kind.value = 'cancelled'
    return
  }
  paying.value = true
  payError.value = ''
  try {
    const replay = order.value.status !== 'PENDING_PAYMENT'
    const next = await mockPayOrder(order.value.id, succeed)
    order.value = next
    kind.value = kindFromOrder(next, replay)
  } catch (caught) {
    const error = asApiError(caught)
    // 冲突可能来自重复支付或状态变化；重新读取后再决定展示结果。
    if (error?.status === 409 && order.value) {
      try {
        const latest = await getOrder(order.value.id)
        if (latest && latest.status !== 'PENDING_PAYMENT' && latest.status !== 'CANCELLED') {
          order.value = latest
          kind.value = 'duplicate'
          return
        }
        if (latest) {
          order.value = latest
          kind.value = kindFromOrder(latest)
          return
        }
      } catch {
        // 无法确认最新状态时继续进入下方失败分支。
      }
    }
    payError.value = error?.message || (caught instanceof Error ? caught.message : '支付失败')
    kind.value = 'failed'
    notify.error(payError.value)
  } finally {
    paying.value = false
  }
}

watch(orderId, () => {
  void load()
}, { immediate: true })
</script>

<template>
  <div class="pay-result-page">
    <div class="wrap">
      <PageLoading v-if="loading && !order" text="加载订单…" />

      <ErrorState
        v-else-if="kind === 'missing' || !order"
        title="订单不存在"
        :description="payError || '请从订单中心查看本人订单。他人订单不会返回。'"
        retry-text="订单中心"
        @retry="router.push('/orders')"
      />

      <section
        v-else
        class="pay-result-card"
        :class="{ 'is-paying': paying }"
        :data-kind="kind"
        :aria-busy="paying"
      >
        <div class="pay-result-icon" :class="`pay-result-icon--${kind}`" aria-hidden="true">
          <svg v-if="kind === 'success'" width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <path d="M20 6 9 17l-5-5" />
          </svg>
          <svg v-else-if="kind === 'duplicate'" width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <path d="M12 9v4m0 4h.01M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
          </svg>
          <svg v-else-if="kind === 'pending'" width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <circle cx="12" cy="12" r="9" />
            <path d="M12 7v6l4 2" />
          </svg>
          <svg v-else-if="kind === 'cancelled'" width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <circle cx="12" cy="12" r="9" />
            <path d="M8 12h8" />
          </svg>
          <svg v-else width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <path d="M18 6 6 18M6 6l12 12" />
          </svg>
        </div>

        <h1>{{ heading }}</h1>
        <p class="pay-result-meta">
          订单号 {{ order.orderNo }} · 实付 {{ formatYuan(order.payAmount) }}
        </p>
        <p class="pay-result-copy">{{ copy }}</p>
        <p v-if="realCheckoutNotice" class="pay-result-copy">{{ realCheckoutNotice }}</p>
        <p v-if="paying" class="pay-result-copy">正在模拟支付…</p>

        <div class="pay-result-actions">
          <button
            v-if="canPay"
            class="btn btn--cta btn--lg"
            type="button"
            :disabled="paying"
            @click="pay(true)"
          >
            {{ paying ? '支付中…' : fromCheckout && kind === 'pending' ? '立即支付' : '重新支付' }}
          </button>
          <button
            v-if="isDev && canPay"
            class="btn btn--ghost"
            type="button"
            :disabled="paying"
            @click="pay(false)"
          >
            模拟失败
          </button>
          <button
            v-if="kind === 'success'"
            class="btn btn--ghost"
            type="button"
            :disabled="paying"
            @click="pay(true)"
          >
            再次发起支付
          </button>
          <RouterLink class="btn btn--primary" :to="`/orders/${order.id}`">查看订单</RouterLink>
          <RouterLink class="btn btn--ghost" to="/">
            {{ kind === 'duplicate' || kind === 'failed' || kind === 'cancelled' ? '返回首页' : '继续逛逛' }}
          </RouterLink>
          <RouterLink v-if="kind === 'success' || kind === 'duplicate'" class="btn btn--text" :to="assistantQuery">
            问 AI 查物流
          </RouterLink>
        </div>
      </section>
    </div>
  </div>
</template>
