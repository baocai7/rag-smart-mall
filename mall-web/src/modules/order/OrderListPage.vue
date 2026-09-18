<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { orderApi, type Order, type OrderStatus } from '@/api/commerce'
import { ORDER_STATUS_LABEL } from '@/types/commerce'
import { useAuthStore } from '@/stores/auth'
import { formatYuan } from '@/utils/money'
import ordersEmptyIllustration from '@/assets/illustrations/ill-orders-empty.svg'

const tabs: Array<{ key: OrderStatus | 'ALL'; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'PENDING_PAYMENT', label: '待支付' },
  { key: 'PAID', label: '已支付' },
  { key: 'PICKING', label: '拣货中' },
  { key: 'SHIPPED', label: '待收货' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CANCELLED', label: '已取消' },
  { key: 'AFTER_SALE', label: '售后' },
]

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const orders = ref<Order[]>([])
const status = ref<OrderStatus | 'ALL'>('ALL')

async function load() {
  if (!auth.user?.id) return
  loading.value = true
  try {
    const q = typeof route.query.status === 'string' ? route.query.status : 'ALL'
    status.value = (tabs.some((t) => t.key === q) ? q : 'ALL') as OrderStatus | 'ALL'
    orders.value = await orderApi.list(auth.user.id, status.value)
  } finally {
    loading.value = false
  }
}

function changeTab(key: OrderStatus | 'ALL') {
  router.replace({ query: key === 'ALL' ? {} : { status: key } })
}

async function cancel(order: Order) {
  await ElMessageBox.confirm('确认取消该待支付订单？库存将释放。', '取消订单')
  await orderApi.cancel(auth.user!.id, order.id)
  ElMessage.success('已取消')
  await load()
}

async function pay(order: Order) {
  router.push(`/pay-result/${order.id}?retry=1`)
}

async function confirm(order: Order) {
  await ElMessageBox.confirm('确认已收到商品？', '确认收货')
  await orderApi.confirm(auth.user!.id, order.id)
  ElMessage.success('已确认收货')
  await load()
}

onMounted(load)
watch(() => route.query.status, load)
</script>

<template>
  <div class="page-container orders-page">
    <p class="typo-caption eyebrow">订单中心</p>
    <h1 class="typo-h1">我的订单</h1>

    <el-tabs :model-value="status" @tab-change="(n: string | number) => changeTab(n as OrderStatus | 'ALL')">
      <el-tab-pane v-for="t in tabs" :key="t.key" :label="t.label" :name="t.key" />
    </el-tabs>

    <PageLoading v-if="loading" />
    <EmptyState
      v-else-if="!orders.length"
      title="暂无订单"
      description="去结算一笔演示订单吧。"
      action-text="去购物车"
      :illustration="ordersEmptyIllustration"
      illustration-alt="空的订单凭证与购物袋"
      @action="router.push('/cart')"
    />

    <div v-else class="list">
      <article v-for="order in orders" :key="order.id" class="card">
        <header>
          <span class="typo-caption">{{ order.orderNo }} · {{ new Date(order.createdAt).toLocaleString() }}</span>
          <span class="status-tag status-tag--info">{{ ORDER_STATUS_LABEL[order.status] }}</span>
        </header>
        <div class="body">
          <div class="thumbs">
            <img v-for="item in order.items" :key="item.skuId" :src="item.cover" :alt="item.title" />
          </div>
          <div class="meta">
            <strong>{{ formatYuan(order.payAmount) }}</strong>
            <p class="typo-caption">共 {{ order.items.reduce((s, i) => s + i.quantity, 0) }} 件</p>
          </div>
        </div>
        <footer>
          <el-button text type="primary" @click="router.push(`/orders/${order.id}`)">详情</el-button>
          <el-button
            v-if="order.status === 'PENDING_PAYMENT'"
            class="btn-action"
            type="warning"
            @click="pay(order)"
          >
            去支付
          </el-button>
          <el-button v-if="order.status === 'PENDING_PAYMENT'" @click="cancel(order)">取消</el-button>
          <el-button v-if="order.status === 'SHIPPED'" type="primary" @click="confirm(order)">
            确认收货
          </el-button>
        </footer>
      </article>
    </div>
  </div>
</template>

<style scoped>
.orders-page {
  padding: 28px 0 48px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

h1 {
  margin: 0 0 12px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.card {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 14px 16px;
  box-shadow: var(--shadow-sm);
}

.card header,
.card footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.card footer {
  justify-content: flex-end;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--border);
}

.body {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-top: 12px;
}

.thumbs {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.thumbs img {
  width: 64px;
  height: 64px;
  object-fit: cover;
  border: 1px solid var(--border);
  border-radius: 2px;
}

.meta {
  text-align: right;
}

.meta p {
  margin: 4px 0 0;
}
</style>
