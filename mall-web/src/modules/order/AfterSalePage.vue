<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import ErrorState from '@/components/common/ErrorState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { applyAfterSale, getOrder } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import { ORDER_STATUS_LABEL, type AfterSaleType, type Order } from '@/types/commerce'
import { formatYuan } from '@/utils/money'
import { afterSaleTicket } from '@/utils/order'

const TYPE_OPTIONS: Array<{ value: AfterSaleType; label: string; hint: string }> = [
  { value: 'REFUND_RETURN', label: '退货退款', hint: '已收到商品并需要寄回时，请选择退货退款。' },
  { value: 'REFUND_ONLY', label: '仅退款', hint: '未收到货或与商家协商一致。' },
  { value: 'EXCHANGE', label: '换货', hint: '商品有质量问题或规格不符。' },
]

const REASONS = ['质量问题', '少发 / 错发', '七天无理由退换', '商品与描述不符', '物流损坏', '其他原因']

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const loading = ref(true)
const submitting = ref(false)
const order = ref<Order | null>(null)
const ticketNo = ref('')
const loadError = ref('')
const evidence = ref<File[]>([])
const previews = ref<string[]>([])

const form = reactive({
  type: 'REFUND_RETURN' as AfterSaleType,
  reason: '',
  description: '',
  skuIds: [] as string[],
})

const orderId = computed(() => String(route.params.id || ''))
const realOrder = computed(() => runtimeConfig.VITE_USE_REAL_ORDER_API)
const eligible = computed(
  () => order.value && ['PAID', 'PICKING', 'SHIPPED', 'COMPLETED', 'AFTER_SALE'].includes(order.value.status),
)
const selectedItems = computed(() => (order.value?.items || []).filter((item) => form.skuIds.includes(item.skuId)))
const refundEstimate = computed(() => selectedItems.value.reduce((sum, item) => sum + Number(item.amount), 0))
const typeHint = computed(() => TYPE_OPTIONS.find((item) => item.value === form.type)?.hint || '')
const canSubmit = computed(
  () => form.skuIds.length > 0 && Boolean(form.reason) && form.description.trim().length >= 10 && !submitting.value,
)
const assistantQuery = computed(() =>
  ticketNo.value ? `/assistant?q=${encodeURIComponent(`我的售后单 ${ticketNo.value} 进度如何`)}` : '/assistant',
)

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

function defaultSkuIds(current: Order) {
  const querySku = typeof route.query.sku === 'string' ? route.query.sku : ''
  if (querySku && current.items.some((item) => item.skuId === querySku)) return [querySku]
  const first = current.items[0]
  return first ? [first.skuId] : []
}

function toggleSku(skuId: string) {
  if (form.skuIds.includes(skuId)) form.skuIds = form.skuIds.filter((id) => id !== skuId)
  else form.skuIds = [...form.skuIds, skuId]
}

function onEvidence(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  const next = [...evidence.value, ...files].slice(0, 3)
  evidence.value = next
}

function removeEvidence(index: number) {
  evidence.value = evidence.value.filter((_, i) => i !== index)
}

async function load() {
  if (!auth.isLoggedIn) {
    await router.replace({ path: '/login', query: { returnUrl: route.fullPath } })
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    const current = await getOrder(orderId.value)
    order.value = current
    if (!current) {
      loadError.value = '订单不存在'
      return
    }
    form.skuIds = defaultSkuIds(current)
    ticketNo.value = current.status === 'AFTER_SALE' ? afterSaleTicket(current) : ''
  } catch (caught) {
    order.value = null
    loadError.value = asApiError(caught)?.message || '订单不存在'
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!order.value || !canSubmit.value) return
  submitting.value = true
  try {
    const result = await applyAfterSale(order.value.id, {
      type: form.type,
      reason: form.reason,
      description: form.description.trim(),
      skuIds: form.skuIds,
    })
    order.value = result.order
    ticketNo.value = result.ticketNo
    notify.success('售后申请已提交')
  } catch (caught) {
    notify.error(asApiError(caught)?.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

watch(evidence, (files) => {
  previews.value.forEach((url) => URL.revokeObjectURL(url))
  previews.value = files.map((file) => URL.createObjectURL(file))
})

onMounted(() => {
  void load()
})

onUnmounted(() => {
  previews.value.forEach((url) => URL.revokeObjectURL(url))
})
</script>

<template>
  <div class="after-sale-page">
    <div class="wrap">
      <nav class="account-breadcrumb" aria-label="面包屑">
        <RouterLink to="/">首页</RouterLink>
        <span>/</span>
        <RouterLink to="/orders">我的订单</RouterLink>
        <span>/</span>
        <RouterLink v-if="order" :to="`/orders/${order.id}`">订单详情</RouterLink>
        <span v-if="order">/</span>
        <strong>申请售后</strong>
      </nav>

      <PageLoading v-if="loading && !order" text="加载订单…" />
      <ErrorState
        v-else-if="realOrder"
        title="售后尚未开放"
        description="真实订单旁路下售后属于 P1，请从订单详情返回。开发期 Mock 路径仍可演示申请售后。"
        retry-text="返回订单"
        @retry="router.push(order ? `/orders/${order.id}` : '/orders')"
      />
      <ErrorState
        v-else-if="!order"
        title="订单不存在"
        :description="loadError || '只能对本人订单申请售后。'"
        retry-text="订单中心"
        @retry="router.push('/orders')"
      />
      <ErrorState
        v-else-if="!eligible"
        title="当前状态不可申请售后"
        :description="`订单当前为「${ORDER_STATUS_LABEL[order.status]}」，仅支付成功后的订单可申请售后。`"
        retry-text="查看订单"
        @retry="router.push(`/orders/${order.id}`)"
      />

      <section v-else-if="ticketNo" class="after-sale-done">
        <div class="pay-result-icon pay-result-icon--success" aria-hidden="true">
          <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
            <path d="M20 6 9 17l-5-5" />
          </svg>
        </div>
        <h1>售后申请已提交</h1>
        <p class="pay-result-copy">服务单号 {{ ticketNo }} · 客服将在 24 小时内审核</p>
        <div class="pay-result-actions">
          <RouterLink class="btn btn--primary" :to="`/orders/${order.id}`">查看订单</RouterLink>
          <RouterLink class="btn btn--ghost" :to="assistantQuery">查询进度</RouterLink>
        </div>
      </section>

      <template v-else>
        <div class="account-page-head">
          <div>
            <span class="micro">AFTER-SALES</span>
            <h1>申请售后</h1>
            <p>订单 {{ order.orderNo }} · 请填写商品问题和期望处理方式。</p>
          </div>
        </div>

        <form class="after-sale-layout" @submit.prevent="submit">
          <div class="after-sale-form">
            <section class="after-sale-section">
              <h2>1. 选择商品</h2>
              <label v-for="item in order.items" :key="item.skuId" class="after-sale-product">
                <input :checked="form.skuIds.includes(item.skuId)" type="checkbox" @change="toggleSku(item.skuId)" />
                <img :src="item.cover" :alt="item.title" width="58" height="58" />
                <div>
                  <strong>{{ item.title }}</strong>
                  <p>{{ item.specsText }} × {{ item.quantity }}</p>
                </div>
                <span>{{ formatYuan(item.amount) }}</span>
              </label>
            </section>

            <section class="after-sale-section">
              <h2>2. 选择处理方式</h2>
              <div class="chips" role="radiogroup" aria-label="处理方式">
                <button
                  v-for="opt in TYPE_OPTIONS"
                  :key="opt.value"
                  class="chip"
                  :class="{ active: form.type === opt.value }"
                  type="button"
                  role="radio"
                  :aria-checked="form.type === opt.value"
                  @click="form.type = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
              <p class="caption">{{ typeHint }}</p>
            </section>

            <section class="after-sale-section">
              <h2>3. 描述问题</h2>
              <div class="field">
                <label for="after-sale-reason">申请原因 <b>*</b></label>
                <select id="after-sale-reason" v-model="form.reason" required>
                  <option value="">请选择原因</option>
                  <option v-for="reason in REASONS" :key="reason" :value="reason">{{ reason }}</option>
                </select>
              </div>
              <div class="field">
                <label for="after-sale-desc">问题描述 <b>*</b></label>
                <textarea
                  id="after-sale-desc"
                  v-model="form.description"
                  required
                  minlength="10"
                  maxlength="300"
                  placeholder="请描述商品问题、使用情况等"
                />
              </div>
              <div class="field">
                <span>图片凭证（选填，最多 3 张）</span>
                <div class="evidence-row">
                  <img v-for="(url, index) in previews" :key="url" :src="url" alt="" @click="removeEvidence(index)" />
                  <label v-if="evidence.length < 3" class="evidence-upload">
                    <input type="file" accept="image/*" hidden @change="onEvidence" />
                    上传图片
                  </label>
                </div>
                <p class="caption">演示环境不会真正上传文件，仅用于界面校验。</p>
              </div>
            </section>
          </div>

          <aside class="after-sale-summary">
            <h2>退款明细</h2>
            <dl>
              <div>
                <dt>已选商品</dt>
                <dd>{{ selectedItems.length }} 件</dd>
              </div>
              <div>
                <dt>商品金额</dt>
                <dd>{{ formatYuan(refundEstimate) }}</dd>
              </div>
              <div>
                <dt>退款方式</dt>
                <dd>原支付账户</dd>
              </div>
              <div class="total">
                <dt>预计退款</dt>
                <dd>{{ formatYuan(refundEstimate) }}</dd>
              </div>
            </dl>
            <button class="btn btn--cta" type="submit" :disabled="!canSubmit">
              {{ submitting ? '提交中…' : '提交售后申请' }}
            </button>
            <p class="caption">提交后客服将在 24 小时内完成审核。预计退款以审核结果为准。</p>
          </aside>
        </form>
      </template>
    </div>
  </div>
</template>
