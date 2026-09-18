<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CircleCheck, Upload } from '@element-plus/icons-vue'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { orderApi, type Order } from '@/api/commerce'
import { ORDER_STATUS_LABEL } from '@/types/commerce'
import { useAuthStore } from '@/stores/auth'
import { formatYuan } from '@/utils/money'
import aftersaleProcessingIllustration from '@/assets/illustrations/ill-aftersale-processing.svg'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const loading = ref(true)
const submitting = ref(false)
const order = ref<Order | null>(null)
const ticketNo = ref('')

const form = reactive({
  type: 'REFUND_RETURN' as 'REFUND_ONLY' | 'REFUND_RETURN' | 'EXCHANGE',
  reason: '',
  description: '',
  evidence: [] as File[],
  selectedSkus: new Set<string>(),
})

const TYPE_OPTIONS = [
  { value: 'REFUND_ONLY', label: '仅退款', hint: '未收到货或与商家协商一致' },
  { value: 'REFUND_RETURN', label: '退货退款', hint: '已收到货，需要退回商品' },
  { value: 'EXCHANGE', label: '换货', hint: '商品有质量问题或规格不符' },
] as const

const REASONS = [
  '质量问题',
  '少发 / 错发',
  '七天无理由退换',
  '商品与描述不符',
  '物流损坏',
  '其他原因',
]

const eligible = computed(
  () =>
    order.value &&
    ['PAID', 'PICKING', 'SHIPPED', 'COMPLETED'].includes(order.value.status),
)

const refundEstimate = computed(() => {
  if (!order.value) return 0
  return order.value.items
    .filter((i) => form.selectedSkus.has(i.skuId))
    .reduce((sum, i) => sum + Number(i.amount), 0)
})

const canSubmit = computed(
  () =>
    form.selectedSkus.size > 0 &&
    form.reason !== '' &&
    form.description.trim().length >= 10,
)

function toggleSku(skuId: string) {
  if (form.selectedSkus.has(skuId)) form.selectedSkus.delete(skuId)
  else form.selectedSkus.add(skuId)
}

async function load() {
  if (!auth.user?.id) return
  loading.value = true
  try {
    order.value = await orderApi.get(auth.user.id, String(route.params.id))
    order.value?.items.forEach((i) => form.selectedSkus.add(i.skuId))
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!canSubmit.value || submitting.value) return
  submitting.value = true
  try {
    // 演示：真实后端为 POST /api/orders/:id/after-sale，此处模拟服务单创建
    await new Promise((r) => setTimeout(r, 600))
    const stamp = new Date()
    ticketNo.value =
      `AS${stamp.getFullYear()}${String(stamp.getMonth() + 1).padStart(2, '0')}${String(stamp.getDate()).padStart(2, '0')}` +
      `-${String(Math.floor(Math.random() * 9000) + 1000)}`
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container after-sale">
    <PageLoading v-if="loading" />

    <ErrorState
      v-else-if="!order"
      title="订单不存在"
      description="只能对本人订单申请售后。"
      @retry="router.push('/orders')"
    />

    <ErrorState
      v-else-if="!eligible"
      title="当前状态不可申请售后"
      :description="`订单当前为「${ORDER_STATUS_LABEL[order.status]}」，仅支付成功后的订单可申请售后。`"
      @retry="router.push(`/orders/${order.id}`)"
    />

    <template v-else-if="!ticketNo">
      <p class="typo-caption eyebrow">C10 · 售后服务</p>
      <div class="head">
        <div>
          <h1 class="typo-h1">申请售后</h1>
          <p class="typo-caption">订单号 {{ order.orderNo }}</p>
        </div>
        <el-button text @click="router.push(`/orders/${order.id}`)">返回订单详情</el-button>
      </div>

      <section class="panel">
        <h2 class="typo-h3">选择售后商品</h2>
        <div
          v-for="item in order.items"
          :key="item.skuId"
          class="item"
          :class="{ 'item--selected': form.selectedSkus.has(item.skuId) }"
          role="checkbox"
          :aria-checked="form.selectedSkus.has(item.skuId)"
          tabindex="0"
          @click="toggleSku(item.skuId)"
          @keyup.enter.space.prevent="toggleSku(item.skuId)"
        >
          <el-checkbox
            :model-value="form.selectedSkus.has(item.skuId)"
            :aria-label="'选择商品：' + item.title"
            @click.stop
            @change="toggleSku(item.skuId)"
          />
          <img :src="item.cover" :alt="item.title" />
          <div class="item__info">
            <strong>{{ item.title }}</strong>
            <p class="typo-caption">{{ item.specsText }} × {{ item.quantity }}</p>
          </div>
          <span class="item__amount">{{ formatYuan(item.amount) }}</span>
        </div>
      </section>

      <section class="panel">
        <h2 class="typo-h3">售后类型</h2>
        <div class="type-grid" role="radiogroup" aria-label="售后类型">
          <button
            v-for="opt in TYPE_OPTIONS"
            :key="opt.value"
            type="button"
            class="type-card"
            :class="{ 'type-card--active': form.type === opt.value }"
            role="radio"
            :aria-checked="form.type === opt.value"
            @click="form.type = opt.value"
          >
            <strong>{{ opt.label }}</strong>
            <span>{{ opt.hint }}</span>
          </button>
        </div>
      </section>

      <section class="panel">
        <h2 class="typo-h3">申请信息</h2>
        <el-form label-position="top">
          <el-form-item label="申请原因" required>
            <el-select v-model="form.reason" placeholder="请选择申请原因" class="reason-select">
              <el-option v-for="r in REASONS" :key="r" :label="r" :value="r" />
            </el-select>
          </el-form-item>
          <el-form-item label="问题描述（至少 10 个字）" required>
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="4"
              maxlength="300"
              show-word-limit
              placeholder="请描述商品问题、使用情况等，客服审核时会参考"
            />
          </el-form-item>
          <el-form-item label="凭证上传（选填，最多 3 张）">
            <el-upload
              :auto-upload="false"
              :limit="3"
              accept="image/*"
              list-type="picture-card"
              :on-change="(file: any) => form.evidence.push(file.raw)"
            >
              <el-icon><Upload /></el-icon>
            </el-upload>
            <p class="typo-caption upload-hint">演示环境不会真正上传，正式环境将存至对象存储（MinIO）。</p>
          </el-form-item>
        </el-form>
      </section>

      <section class="panel submit-bar">
        <div>
          <p class="typo-caption">预计退款金额（以客服审核为准）</p>
          <strong class="refund">{{ formatYuan(refundEstimate) }}</strong>
        </div>
        <el-button
          class="btn-action"
          type="warning"
          size="large"
          :loading="submitting"
          :disabled="!canSubmit"
          @click="submit"
        >
          提交售后申请
        </el-button>
      </section>
    </template>

    <section v-else class="panel success">
      <img
        class="success__illustration"
        :src="aftersaleProcessingIllustration"
        alt="售后凭证与处理中时钟"
      />
      <el-icon class="success__icon"><CircleCheck /></el-icon>
      <h1 class="typo-h1">售后申请已提交</h1>
      <p class="typo-caption">服务单号 {{ ticketNo }}</p>
      <p class="success__hint">
        客服将在 24 小时内完成审核，审核结果会同步到订单时间线；你也可以随时在 AI 助手中查询进度。
      </p>
      <div class="success__actions">
        <el-button class="btn-brand" @click="router.push(`/orders/${order.id}`)">查看订单</el-button>
        <el-button
          text
          @click="router.push({ path: '/assistant', query: { q: `我的售后单 ${ticketNo} 进度如何` } })"
        >
          问 AI 查进度
        </el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.after-sale {
  padding: 28px 0 48px;
  max-width: 760px;
}

.success__illustration {
  display: block;
  width: min(100%, 280px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
  margin: 0 auto 10px;
  border-radius: 16px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.head h1 {
  margin: 0 0 6px;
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

.item {
  display: grid;
  grid-template-columns: 28px 64px 1fr auto;
  gap: 12px;
  align-items: center;
  padding: 12px 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  margin-bottom: 10px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.item:hover {
  border-color: var(--brand);
}

.item--selected {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.item:focus-visible {
  outline: 2px solid var(--focus);
  outline-offset: 2px;
}

.item img {
  width: 64px;
  height: 64px;
  object-fit: cover;
  border-radius: 8px;
}

.item__info p {
  margin: 4px 0 0;
}

.item__amount {
  font-family: var(--font-en);
  font-weight: 700;
}

.type-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.type-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 84px;
  padding: 14px;
  text-align: left;
  color: var(--ink);
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease, transform 0.15s ease;
}

.type-card:hover {
  border-color: var(--brand);
  transform: translateY(-1px);
}

.type-card--active {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.type-card strong {
  font-size: 15px;
}

.type-card span {
  font-size: 12px;
  color: var(--ink-secondary);
  line-height: 1.5;
}

.reason-select {
  width: 100%;
  max-width: 320px;
}

.upload-hint {
  margin: 8px 0 0;
}

.submit-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.submit-bar p {
  margin: 0 0 4px;
}

.refund {
  font-family: var(--font-en);
  font-size: 24px;
  color: var(--action);
}

.success {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 56px 24px;
  text-align: center;
}

.success__icon {
  font-size: 52px;
  color: var(--success);
}

.success h1 {
  margin: 0;
}

.success__hint {
  max-width: 40em;
  margin: 0;
  color: var(--ink-secondary);
  line-height: 1.7;
}

.success__actions {
  display: flex;
  gap: 12px;
  margin-top: 14px;
}

@media (max-width: 640px) {
  .type-grid {
    grid-template-columns: 1fr;
  }

  .submit-bar {
    flex-direction: column;
    align-items: stretch;
    text-align: center;
  }

  .item {
    grid-template-columns: 28px 52px 1fr;
  }

  .item__amount {
    grid-column: 3;
    justify-self: end;
  }

  .item img {
    width: 52px;
    height: 52px;
  }
}
</style>
