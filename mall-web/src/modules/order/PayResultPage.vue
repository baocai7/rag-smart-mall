<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi, type Order } from '@/api/commerce'
import { useAuthStore } from '@/stores/auth'
import { formatYuan } from '@/utils/money'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { ORDER_STATUS_LABEL } from '@/types/commerce'
import paymentProcessingIllustration from '@/assets/illustrations/ill-payment-processing.svg'
import paymentFailedIllustration from '@/assets/illustrations/ill-payment-failed.svg'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const loading = ref(true)
const paying = ref(false)
const order = ref<Order | null>(null)
const replay = ref(false)

async function load() {
  if (!auth.user?.id) {
    router.replace({ path: '/login', query: { returnUrl: route.fullPath } })
    return
  }
  loading.value = true
  replay.value = false
  try {
    const id = String(route.params.id)
    let current = await orderApi.get(auth.user.id, id)
    if (!current) {
      order.value = null
      return
    }
    if (current.status === 'PENDING_PAYMENT' && route.query.retry === '1') {
      paying.value = true
      try {
        current = await orderApi.mockPay(auth.user.id, id, true)
        ElMessage.success('模拟支付成功')
        await router.replace({ path: `/pay-result/${id}`, query: { from: 'retry' } })
      } catch (e) {
        ElMessage.error(e instanceof Error ? e.message : '支付失败')
      } finally {
        paying.value = false
      }
    } else if (current.status !== 'PENDING_PAYMENT' && route.query.from === 'checkout') {
      replay.value = true
    }
    order.value = current
  } finally {
    loading.value = false
  }
}

function retryPay() {
  router.replace({ path: route.path, query: { retry: '1' } })
}

watch(() => [route.params.id, route.query.retry], load, { immediate: true })
</script>

<template>
  <div class="page-container result-page">
    <PageLoading v-if="loading || paying" :text="paying ? '正在模拟支付…' : '加载订单…'" />
    <ErrorState
      v-else-if="!order"
      title="订单不存在"
      description="请从订单中心查看本人订单。"
      retry-text="订单中心"
      @retry="router.push('/orders')"
    />

    <div v-else class="card" :class="{ success: order.status !== 'PENDING_PAYMENT' }">
      <img
        v-if="order.status === 'PENDING_PAYMENT'"
        class="result-illustration"
        :src="paymentProcessingIllustration"
        alt="支付处理中，凭证旁显示等待时钟"
      />
      <img
        v-else-if="route.query.failed === '1'"
        class="result-illustration"
        :src="paymentFailedIllustration"
        alt="支付失败，凭证旁显示返回路径"
      />
      <div class="icon" aria-hidden="true">
        <span v-if="order.status !== 'PENDING_PAYMENT'" class="check" />
        <span v-else class="warn" />
      </div>
      <h1 class="typo-h1">
        {{ order.status === 'PENDING_PAYMENT' ? '待支付' : '支付成功' }}
      </h1>
      <p class="typo-caption">
        订单号 {{ order.orderNo }} · 状态 {{ ORDER_STATUS_LABEL[order.status] }}
      </p>
      <p class="amount">{{ formatYuan(order.payAmount) }}</p>
      <p v-if="replay" class="typo-caption">已返回订单当前状态；重复支付回调不会重复扣款（幂等）。</p>

      <div class="actions">
        <el-button type="primary" size="large" @click="router.push(`/orders/${order.id}`)">
          查看订单
        </el-button>
        <el-button
          v-if="order.status === 'PENDING_PAYMENT'"
          class="btn-action"
          type="warning"
          size="large"
          @click="retryPay"
        >
          重试模拟支付
        </el-button>
        <el-button size="large" @click="router.push('/')">返回首页</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.result-page {
  padding: 48px 0;
  display: grid;
  place-items: center;
}

.card {
  width: min(100%, 480px);
  text-align: center;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 40px 28px;
  box-shadow: var(--shadow-md);
}

.result-illustration {
  display: block;
  width: min(100%, 280px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
  margin: -8px auto 12px;
  border-radius: 16px;
}

.icon {
  width: 64px;
  height: 64px;
  margin: 0 auto 16px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #fbf3e0;
}

.success .icon {
  background: #e8f6ee;
}

.check {
  width: 28px;
  height: 14px;
  border-left: 3px solid var(--success);
  border-bottom: 3px solid var(--success);
  transform: rotate(-45deg) translate(2px, -2px);
  animation: pop 0.35s ease both;
}

.warn {
  width: 6px;
  height: 22px;
  background: var(--warning);
  border-radius: 3px;
  position: relative;
}

.warn::after {
  content: '';
  position: absolute;
  bottom: -10px;
  left: 0;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--warning);
}

@keyframes pop {
  from {
    opacity: 0;
    transform: rotate(-45deg) scale(0.6) translate(2px, -2px);
  }
  to {
    opacity: 1;
    transform: rotate(-45deg) scale(1) translate(2px, -2px);
  }
}

h1 {
  margin: 0 0 8px;
}

.amount {
  margin: 16px 0;
  font-size: 32px;
  font-family: var(--font-en);
  color: var(--action);
  font-weight: 700;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  margin-top: 20px;
}
</style>
