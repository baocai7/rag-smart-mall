<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { orderApi, type Order } from '@/api/commerce'
import { ORDER_STATUS_LABEL, type OrderStatus } from '@/types/commerce'
import { useAuthStore } from '@/stores/auth'
import { formatYuan } from '@/utils/money'
import logisticsEmptyIllustration from '@/assets/illustrations/ill-logistics-empty.svg'

const STEPS: OrderStatus[] = [
  'PENDING_PAYMENT',
  'PAID',
  'PICKING',
  'SHIPPED',
  'COMPLETED',
]

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const order = ref<Order | null>(null)

const activeStep = computed(() => {
  if (!order.value) return 0
  if (order.value.status === 'CANCELLED' || order.value.status === 'AFTER_SALE') return 0
  return Math.max(0, STEPS.indexOf(order.value.status))
})

async function load() {
  if (!auth.user?.id) return
  loading.value = true
  try {
    order.value = await orderApi.get(auth.user.id, String(route.params.id))
  } finally {
    loading.value = false
  }
}

async function cancel() {
  await ElMessageBox.confirm('确认取消？', '取消订单')
  order.value = await orderApi.cancel(auth.user!.id, order.value!.id)
  ElMessage.success('已取消')
}

async function pay() {
  router.push(`/pay-result/${order.value!.id}?retry=1`)
}

async function shipDemo() {
  order.value = await orderApi.shipDemo(auth.user!.id, order.value!.id)
  ElMessage.success('演示发货成功')
}

async function confirm() {
  await ElMessageBox.confirm('确认已收到商品？', '确认收货')
  order.value = await orderApi.confirm(auth.user!.id, order.value!.id)
  ElMessage.success('已确认收货')
}

onMounted(load)
watch(() => route.params.id, load)
</script>

<template>
  <div class="page-container detail">
    <PageLoading v-if="loading" />
    <ErrorState
      v-else-if="!order"
      title="订单不存在"
      description="只能查看本人订单；越权对象按不存在处理。"
      @retry="router.push('/orders')"
    />

    <template v-else>
      <p class="typo-caption eyebrow">订单详情</p>
      <div class="head">
        <div>
          <h1 class="typo-h1">{{ ORDER_STATUS_LABEL[order.status] }}</h1>
          <p class="typo-caption">{{ order.orderNo }} · {{ new Date(order.createdAt).toLocaleString() }}</p>
        </div>
        <div class="actions">
          <el-button v-if="order.status === 'PENDING_PAYMENT'" class="btn-action" type="warning" @click="pay">
            去支付
          </el-button>
          <el-button v-if="order.status === 'PENDING_PAYMENT'" @click="cancel">取消订单</el-button>
          <el-button
            v-if="order.status === 'PAID' || order.status === 'PICKING'"
            type="primary"
            plain
            @click="shipDemo"
          >
            模拟发货（演示）
          </el-button>
          <el-button v-if="order.status === 'SHIPPED'" type="primary" @click="confirm">确认收货</el-button>
          <el-button
            v-if="['PAID', 'PICKING', 'SHIPPED', 'COMPLETED'].includes(order.status)"
            plain
            @click="router.push(`/orders/${order.id}/after-sale`)"
          >
            申请售后
          </el-button>
          <el-button @click="router.push({ path: '/assistant', query: { q: `我的订单 ${order.orderNo} 到哪了` } })">
            用 AI 查状态
          </el-button>
        </div>
      </div>

      <el-steps
        v-if="order.status !== 'CANCELLED' && order.status !== 'AFTER_SALE'"
        :active="activeStep"
        finish-status="success"
        align-center
        class="steps"
      >
        <el-step v-for="s in STEPS" :key="s" :title="ORDER_STATUS_LABEL[s]" />
      </el-steps>

      <section class="panel">
        <h2 class="typo-h3">状态时间线</h2>
        <el-timeline>
          <el-timeline-item
            v-for="(ev, idx) in [...order.timeline].reverse()"
            :key="idx"
            :timestamp="new Date(ev.at).toLocaleString()"
          >
            {{ ev.label }}
            <span v-if="ev.actor" class="typo-caption"> · {{ ev.actor }}</span>
          </el-timeline-item>
        </el-timeline>
      </section>

      <section class="panel">
        <h2 class="typo-h3">收货快照</h2>
        <p>
          {{ order.addressSnapshot.receiver }} {{ order.addressSnapshot.phone }}
        </p>
        <p class="typo-caption">
          {{ order.addressSnapshot.province }}{{ order.addressSnapshot.city }}{{ order.addressSnapshot.district }}
          {{ order.addressSnapshot.detail }}
        </p>
        <p class="typo-caption">地址快照不随地址簿修改而变化</p>
      </section>

      <section class="panel">
        <h2 class="typo-h3">商品明细</h2>
        <div v-for="item in order.items" :key="item.skuId" class="item">
          <img :src="item.cover" :alt="item.title" />
          <div>
            <strong>{{ item.title }}</strong>
            <p class="typo-caption">{{ item.specsText }} × {{ item.quantity }}</p>
          </div>
          <span>{{ formatYuan(item.amount) }}</span>
        </div>
        <div class="amount-rows">
          <div><span>商品金额</span><span>{{ formatYuan(order.goodsAmount) }}</span></div>
          <div><span>运费</span><span>{{ formatYuan(order.freightAmount) }}</span></div>
          <div class="pay"><span>实付</span><strong>{{ formatYuan(order.payAmount) }}</strong></div>
        </div>
      </section>

      <section v-if="order.shipment" class="panel">
        <h2 class="typo-h3">物流</h2>
        <p>{{ order.shipment.company }} · {{ order.shipment.trackingNo }}</p>
        <el-timeline>
          <el-timeline-item
            v-for="(ev, idx) in order.shipment.events"
            :key="idx"
            :timestamp="new Date(ev.at).toLocaleString()"
          >
            {{ ev.label }}
          </el-timeline-item>
        </el-timeline>
      </section>
      <section v-else class="panel logistics-empty">
        <div>
          <h2 class="typo-h3">暂无物流更新</h2>
          <p class="typo-caption">包裹发出后，物流轨迹会显示在这里。</p>
        </div>
        <img :src="logisticsEmptyIllustration" alt="包裹与尚未更新的物流节点" loading="lazy" />
      </section>
    </template>
  </div>
</template>

<style scoped>
.detail {
  padding: 28px 0 48px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

.head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.head h1 {
  margin: 0 0 6px;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.steps {
  margin-bottom: 20px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 18px;
  margin-bottom: 14px;
}

.panel h2 {
  margin: 0 0 12px;
}

.logistics-empty {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.logistics-empty p {
  margin: 0;
}

.logistics-empty img {
  width: 180px;
  aspect-ratio: 3 / 2;
  object-fit: contain;
  border-radius: 12px;
}

@media (max-width: 640px) {
  .logistics-empty {
    align-items: flex-start;
    flex-direction: column;
  }

  .logistics-empty img {
    width: min(100%, 240px);
    align-self: center;
  }
}

.item {
  display: grid;
  grid-template-columns: 64px 1fr auto;
  gap: 12px;
  align-items: center;
  padding: 10px 0;
  border-top: 1px solid var(--border);
}

.item:first-of-type {
  border-top: 0;
}

.item img {
  width: 64px;
  height: 64px;
  object-fit: cover;
  border-radius: 8px;
}

.item p {
  margin: 4px 0 0;
}

.amount-rows {
  margin-top: 12px;
  border-top: 1px solid var(--border);
  padding-top: 12px;
}

.amount-rows > div {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
  color: var(--ink-secondary);
}

.pay {
  color: var(--ink) !important;
}

.pay strong {
  color: var(--action);
  font-size: 18px;
  font-family: var(--font-en);
}
</style>
