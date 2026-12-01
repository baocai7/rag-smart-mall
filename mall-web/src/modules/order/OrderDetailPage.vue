<script setup lang="ts">
/** 订单详情根据返回状态组织进度和可用操作，商品金额及物流取订单快照；演示发货与售后入口受页面开关限制。 */
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import ConfirmActionDialog from '@/components/common/ConfirmActionDialog.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { cancelOrder, confirmOrder, getOrder, shipOrderDemo } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAuthStore } from '@/stores/auth'
import type { Order } from '@/types/commerce'
import { maskPhone } from '@/utils/account'
import { formatDateTime, formatShortDateTime } from '@/utils/datetime'
import { formatYuan } from '@/utils/money'
import { afterSaleTicket, orderDiscount, orderHeroCopy, orderItemCount, progressSteps } from '@/utils/order'

const isDev = import.meta.env.DEV
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const { addSku, addingId } = useAddToCart()

const loading = ref(true)
const acting = ref(false)
const order = ref<Order | null>(null)
const loadError = ref('')
const pendingCancel = ref(false)
const pendingReceive = ref(false)

const orderId = computed(() => String(route.params.id || ''))
const hero = computed(() => (order.value ? orderHeroCopy(order.value) : null))
const steps = computed(() => (order.value ? progressSteps(order.value) : []))
const showProgress = computed(() => {
  const status = order.value?.status
  return status !== 'CANCELLED' && status !== 'AFTER_SALE'
})
const latestShipment = computed(() => order.value?.shipment?.events[0])
const assistantCta = computed(() => {
  if (!order.value) return null
  const { status, orderNo } = order.value
  if (status === 'AFTER_SALE') {
    const ticket = afterSaleTicket(order.value)
    return ticket
      ? { label: '查询售后进度', to: `/assistant?q=${encodeURIComponent(`我的售后单 ${ticket} 进度如何`)}` }
      : null
  }
  if (status === 'SHIPPED' || status === 'PAID' || status === 'PICKING') {
    return {
      label: '查询物流',
      to: `/assistant?q=${encodeURIComponent(`我的订单 ${orderNo} 到哪了`)}`,
    }
  }
  if (status === 'COMPLETED') {
    return {
      label: '问售后政策',
      to: `/assistant?q=${encodeURIComponent(`订单 ${orderNo} 还能申请售后吗`)}`,
    }
  }
  if (status === 'PENDING_PAYMENT') {
    return {
      label: '问支付问题',
      to: `/assistant?q=${encodeURIComponent(`订单 ${orderNo} 支付遇到问题怎么办`)}`,
    }
  }
  if (status === 'CANCELLED') {
    return {
      label: '问 AI',
      to: `/assistant?q=${encodeURIComponent(`订单 ${orderNo} 取消后还能重新下单吗`)}`,
    }
  }
  return null
})
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)
const canAfterSale = computed(
  () =>
    !realOrder.value &&
    ['PAID', 'PICKING', 'SHIPPED', 'COMPLETED', 'AFTER_SALE'].includes(order.value?.status || ''),
)

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

/** 要求登录后读取当前路由订单；失败清空旧订单，避免把上一笔详情当作本次结果展示。 */
async function load() {
  if (!auth.isLoggedIn) {
    await router.replace({ path: '/login', query: { returnUrl: route.fullPath } })
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    order.value = await getOrder(orderId.value)
    if (!order.value) loadError.value = '订单不存在'
  } catch (caught) {
    order.value = null
    loadError.value = asApiError(caught)?.message || '订单不存在'
  } finally {
    loading.value = false
  }
}

/** 用 acting 阻止重复动作，成功采用接口返回的最新订单；失败保留确认弹窗供用户处理。 */
async function confirmCancel() {
  if (!order.value || acting.value) return
  acting.value = true
  try {
    order.value = await cancelOrder(order.value.id)
    pendingCancel.value = false
    notify.success('订单已取消，库存已释放')
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '取消失败')
  } finally {
    acting.value = false
  }
}

/** 用户确认后发起收货动作；具体状态合法性由订单接口判断，finally 释放忙碌态。 */
async function confirmReceive() {
  if (!order.value || acting.value) return
  acting.value = true
  try {
    order.value = await confirmOrder(order.value.id)
    pendingReceive.value = false
    notify.success('已确认收货')
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '确认收货失败')
  } finally {
    acting.value = false
  }
}

/** 调用明确的演示发货入口，不代表真实仓库或物流事件。 */
async function shipDemo() {
  if (!order.value || acting.value) return
  acting.value = true
  try {
    order.value = await shipOrderDemo(order.value.id)
    notify.success('演示发货成功')
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '发货失败')
  } finally {
    acting.value = false
  }
}

/** 逐项尝试重新加购，允许部分成功；任意一项成功即给出提示，不回滚已加入的商品。 */
async function buyAgain() {
  if (!order.value) return
  let added = 0
  for (const item of order.value.items) {
    const ok = await addSku(item.productId, item.skuId, item.quantity, { silent: true })
    if (ok) added += 1
  }
  if (added) notify.success('已再次加入购物车')
}

onMounted(() => {
  void load()
})

/** 这里只复位 acting 标记，没有中止该页面直接发出的订单读取或操作请求。 */
onUnmounted(() => {
  acting.value = false
})

watch(orderId, () => {
  void load()
})
</script>

<template>
  <div class="order-detail-page">
    <div class="wrap">
      <nav class="account-breadcrumb" aria-label="面包屑">
        <RouterLink to="/">首页</RouterLink>
        <span>/</span>
        <RouterLink to="/account">个人中心</RouterLink>
        <span>/</span>
        <RouterLink to="/orders">我的订单</RouterLink>
        <span>/</span>
        <strong>订单详情</strong>
      </nav>

      <PageLoading v-if="loading && !order" text="加载订单…" />
      <ErrorState
        v-else-if="!order"
        title="订单不存在"
        :description="loadError || '只能查看本人订单；越权对象按不存在处理。'"
        retry-text="订单中心"
        @retry="router.push('/orders')"
      />

      <template v-else>
        <section class="order-detail-hero">
          <div class="order-detail-hero__status">
            <span class="order-state-label">{{ hero?.label }}</span>
            <h1>{{ hero?.title }}</h1>
            <p>{{ hero?.description }}</p>
          </div>
          <div class="order-detail-hero__meta">
            <div>
              <span>订单编号</span>
              <strong>{{ order.orderNo }}</strong>
            </div>
            <div>
              <span>下单时间</span>
              <strong>{{ formatDateTime(order.createdAt) }}</strong>
            </div>
          </div>
          <div class="order-detail-hero__actions">
            <RouterLink v-if="order.status === 'PENDING_PAYMENT'" class="btn btn--cta btn--sm" :to="`/pay-result/${order.id}?from=orders`">
              立即付款
            </RouterLink>
            <button
              v-if="order.status === 'PENDING_PAYMENT'"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="pendingCancel = true"
            >
              取消订单
            </button>
            <button
              v-if="isDev && !realOrder && (order.status === 'PAID' || order.status === 'PICKING')"
              class="btn btn--ghost btn--sm"
              type="button"
              :disabled="acting"
              @click="shipDemo"
            >
              模拟发货
            </button>
            <RouterLink
              v-if="canAfterSale && order.status !== 'AFTER_SALE'"
              class="btn btn--ghost btn--sm"
              :to="`/orders/${order.id}/after-sale`"
            >
              申请售后
            </RouterLink>
            <RouterLink v-if="assistantCta" class="btn btn--ghost btn--sm" :to="assistantCta.to">
              {{ assistantCta.label }}
            </RouterLink>
            <button
              v-if="order.status === 'SHIPPED'"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="notify.success('已提醒物流更新（演示）')"
            >
              催物流
            </button>
            <button
              v-if="order.status === 'SHIPPED'"
              class="btn btn--primary btn--sm"
              type="button"
              @click="pendingReceive = true"
            >
              确认收货
            </button>
            <button
              v-if="order.status === 'COMPLETED' || order.status === 'CANCELLED'"
              class="btn btn--ghost btn--sm"
              type="button"
              :disabled="Boolean(addingId)"
              @click="buyAgain"
            >
              再次购买
            </button>
          </div>
        </section>

        <ol v-if="showProgress" class="order-progress" aria-label="订单进度">
          <li v-for="(step, index) in steps" :key="step.title" :class="step.state">
            <i>{{ index + 1 }}</i>
            <div>
              <strong>{{ step.title }}</strong>
              <span>{{ step.time }}</span>
            </div>
          </li>
        </ol>

        <div class="order-detail-layout">
          <div class="order-detail-primary">
            <section class="order-panel shipment-panel">
              <div class="order-panel__head">
                <div>
                  <span class="micro">DELIVERY</span>
                  <h2>物流动态</h2>
                </div>
                <div class="shipment-panel__meta">
                  <span v-if="order.shipment">{{ order.shipment.company }} · {{ order.shipment.trackingNo }}</span>
                  <button
                    class="btn btn--text btn--sm"
                    type="button"
                    :disabled="loading || acting"
                    @click="load"
                  >
                    刷新
                  </button>
                </div>
              </div>
              <template v-if="order.shipment">
                <div class="shipment-latest">
                  <div class="shipment-latest__icon" aria-hidden="true">
                    <svg viewBox="0 0 24 24">
                      <path d="M3 7h11v10H3zM14 10h4l3 3v4h-7z" />
                      <circle cx="7" cy="18" r="2" />
                      <circle cx="18" cy="18" r="2" />
                    </svg>
                  </div>
                  <div>
                    <strong>{{ latestShipment?.label || '运输中' }}</strong>
                    <p>{{ formatDateTime(latestShipment?.at) }} · {{ order.addressSnapshot.city }}</p>
                  </div>
                  <RouterLink v-if="assistantCta" :to="assistantCta.to">
                    问 AI 查物流 <span aria-hidden="true">→</span>
                  </RouterLink>
                </div>
                <div v-if="order.shipment.events.length" class="shipment-history">
                  <div v-for="(event, index) in order.shipment.events" :key="`${event.at}-${index}`">
                    <time>{{ formatShortDateTime(event.at) }}</time>
                    <p>{{ event.label }}</p>
                  </div>
                </div>
                <p v-else class="order-empty-copy">运单已生成，物流节点写入后会出现在这里。可点刷新。</p>
              </template>
              <p v-else class="order-empty-copy">
                {{
                  order.status === 'PAID' || order.status === 'PICKING'
                    ? '仓库拣货发货后，承运商与运单、可见物流节点会显示在这里。'
                    : '包裹发出后，物流轨迹会显示在这里。'
                }}
              </p>
            </section>

            <section class="order-panel">
              <div class="order-panel__head">
                <div>
                  <span class="micro">ITEMS</span>
                  <h2>商品清单</h2>
                </div>
                <span>共 {{ orderItemCount(order) }} 件</span>
              </div>
              <div class="order-products-table">
                <div v-for="item in order.items" :key="item.skuId" class="order-product-row">
                  <img :src="item.cover" :alt="item.title" width="62" height="62" />
                  <div>
                    <strong>{{ item.title }}</strong>
                    <p>{{ item.specsText }}</p>
                  </div>
                  <span>× {{ item.quantity }}</span>
                  <b>{{ formatYuan(item.amount) }}</b>
                  <RouterLink
                    v-if="canAfterSale && order.status !== 'AFTER_SALE'"
                    :to="`/orders/${order.id}/after-sale?sku=${encodeURIComponent(item.skuId)}`"
                  >
                    申请售后
                  </RouterLink>
                </div>
              </div>
            </section>
          </div>

          <aside class="order-detail-aside">
            <section class="order-panel order-payment">
              <div class="order-panel__head">
                <div>
                  <span class="micro">PAYMENT</span>
                  <h2>订单金额</h2>
                </div>
              </div>
              <dl>
                <div>
                  <dt>商品总额</dt>
                  <dd>{{ formatYuan(order.goodsAmount) }}</dd>
                </div>
                <div>
                  <dt>运费</dt>
                  <dd>{{ formatYuan(order.freightAmount) }}</dd>
                </div>
                <div>
                  <dt>优惠</dt>
                  <dd>- {{ formatYuan(orderDiscount(order)) }}</dd>
                </div>
                <div class="total">
                  <dt>实付款</dt>
                  <dd>{{ formatYuan(order.payAmount) }}</dd>
                </div>
              </dl>
            </section>
            <section class="order-panel order-info-panel">
              <div class="order-info-section">
                <h2>收货信息</h2>
                <strong>{{ order.addressSnapshot.receiver }}&nbsp;&nbsp;{{ maskPhone(order.addressSnapshot.phone) }}</strong>
                <p>
                  {{ order.addressSnapshot.province }} {{ order.addressSnapshot.city }} {{ order.addressSnapshot.district }}
                  {{ order.addressSnapshot.detail }}
                </p>
                <p class="caption">地址快照不随地址簿修改而变化</p>
              </div>
              <div class="order-info-section">
                <h2>支付信息</h2>
                <p><span>支付方式</span><strong>在线支付</strong></p>
                <p>
                  <span>支付时间</span>
                  <strong>{{ order.paidAt ? formatShortDateTime(order.paidAt) : '尚未支付' }}</strong>
                </p>
              </div>
              <div v-if="order.remark" class="order-info-section">
                <h2>订单备注</h2>
                <p>{{ order.remark }}</p>
              </div>
              <div class="order-info-section">
                <h2>需要帮助？</h2>
                <RouterLink :to="`/assistant?q=${encodeURIComponent(`订单 ${order.orderNo} 有什么问题可以处理`)}`">
                  联系 AI 客服 <span aria-hidden="true">→</span>
                </RouterLink>
              </div>
            </section>
          </aside>
        </div>
      </template>
    </div>

    <ConfirmActionDialog
      :model-value="pendingCancel"
      title="取消订单"
      description="确认取消该待支付订单？预占库存将释放。"
      confirm-text="取消订单"
      danger
      :busy="acting"
      @update:model-value="(open) => { pendingCancel = open }"
      @confirm="confirmCancel"
    />
    <ConfirmActionDialog
      :model-value="pendingReceive"
      title="确认收货"
      description="确认已收到商品？确认后订单将标记为已完成。"
      confirm-text="确认收货"
      :busy="acting"
      @update:model-value="(open) => { pendingReceive = open }"
      @confirm="confirmReceive"
    />
  </div>
</template>
