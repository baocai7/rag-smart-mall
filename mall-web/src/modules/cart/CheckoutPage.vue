<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import { addressApi, orderApi, type Address, type CheckoutPreview } from '@/api/commerce'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { formatYuan } from '@/utils/money'
import addressEmptyIllustration from '@/assets/illustrations/ill-address-empty.svg'
import checkoutExpiredIllustration from '@/assets/illustrations/ill-checkout-expired.svg'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const loading = ref(true)
const submitting = ref(false)
const addresses = ref<Address[]>([])
const addressId = ref('')
const remark = ref('')
const preview = ref<CheckoutPreview | null>(null)
const previewExpired = ref(false)
const idempotencyKey = ref('')

const selectedAddress = computed(() => addresses.value.find((a) => a.id === addressId.value))

onMounted(async () => {
  if (!auth.user?.id) {
    router.replace({ path: '/login', query: { returnUrl: '/checkout' } })
    return
  }
  idempotencyKey.value = `idem_${auth.user.id}_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`
  try {
    addresses.value = await addressApi.list(auth.user.id)
    addressId.value = addresses.value.find((a) => a.isDefault)?.id || addresses.value[0]?.id || ''
    preview.value = await orderApi.preview(auth.user.id)
    if (preview.value.invalidLines.length) {
      await ElMessageBox.alert(
        preview.value.invalidLines.map((i) => i.message).join('\n'),
        '部分商品不可结算',
        { type: 'error' },
      )
      router.replace('/cart')
      return
    }
    if (!preview.value.items.length) {
      ElMessage.warning('没有可结算商品')
      router.replace('/cart')
    }
  } catch (e) {
    previewExpired.value = true
    ElMessage.error(e instanceof Error ? e.message : '结算预览失败')
  } finally {
    loading.value = false
  }
})

async function submit() {
  if (!auth.user?.id || !preview.value) return
  if (!addressId.value) {
    ElMessage.warning('请选择收货地址')
    return
  }
  submitting.value = true
  try {
    const order = await orderApi.create(auth.user.id, {
      previewToken: preview.value.previewToken,
      addressId: addressId.value,
      remark: remark.value,
      idempotencyKey: idempotencyKey.value,
    })
    await cart.load()
    // Auto mock-pay for demo continuity; result page can also replay
    try {
      await orderApi.mockPay(auth.user.id, order.id, true)
    } catch {
      // stay pending if pay fails
    }
    router.replace({ path: `/pay-result/${order.id}`, query: { from: 'checkout' } })
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '下单失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="page-container checkout-page">
    <p class="typo-caption eyebrow">确认订单</p>
    <h1 class="typo-h1">确认订单</h1>

    <PageLoading v-if="loading" text="正在服务端重算结算金额…" />

    <ErrorState
      v-else-if="previewExpired"
      title="结算信息需要刷新"
      description="结算预览已过期或暂时不可用，请重新获取最新的商品与金额。"
      retry-text="重新获取"
      :illustration="checkoutExpiredIllustration"
      illustration-alt="订单摘要与刷新时钟"
      @retry="router.go(0)"
    />

    <div v-else-if="preview" class="layout">
      <div class="left">
        <section class="panel">
          <div class="panel__head">
            <h2 class="typo-h3">收货地址</h2>
            <el-button text type="primary" @click="router.push('/account/addresses')">
              管理地址
            </el-button>
          </div>
          <div v-if="!addresses.length" class="address-empty">
            <img :src="addressEmptyIllustration" alt="地址卡片和定位标记" loading="lazy" />
            <div>
              <strong>还没有收货地址</strong>
              <p class="typo-caption">新增地址后才能提交订单。</p>
            </div>
          </div>
          <button
            v-for="addr in addresses"
            :key="addr.id"
            type="button"
            class="addr"
            :class="{ active: addr.id === addressId }"
            @click="addressId = addr.id"
          >
            <strong>{{ addr.receiver }} {{ addr.phone }}</strong>
            <span class="typo-caption">
              {{ addr.province }}{{ addr.city }}{{ addr.district }} {{ addr.detail }}
            </span>
            <span v-if="addr.isDefault" class="status-tag status-tag--success">默认</span>
          </button>
        </section>

        <section class="panel">
          <h2 class="typo-h3">商品清单（快照）</h2>
          <div v-for="item in preview.items" :key="item.skuId" class="item">
            <img :src="item.cover" :alt="item.title" />
            <div>
              <strong>{{ item.title }}</strong>
              <p class="typo-caption">{{ item.specsText }} × {{ item.quantity }}</p>
            </div>
            <span class="mono">{{ formatYuan(item.amount) }}</span>
          </div>
        </section>

        <section class="panel">
          <h2 class="typo-h3">备注</h2>
          <el-input v-model="remark" type="textarea" :rows="2" maxlength="100" show-word-limit />
        </section>
      </div>

      <aside class="right panel sticky">
        <h2 class="typo-h3">金额明细</h2>
        <div class="row"><span>商品金额</span><span>{{ formatYuan(preview.goodsAmount) }}</span></div>
        <div class="row"><span>运费</span><span>{{ formatYuan(preview.freightAmount) }}</span></div>
        <div class="row total">
          <span>应付</span><strong>{{ formatYuan(preview.payAmount) }}</strong>
        </div>
        <p class="typo-caption">
          收货：{{ selectedAddress ? `${selectedAddress.receiver} ${selectedAddress.phone}` : '未选择' }}
        </p>
        <el-button
          class="btn-action"
          type="warning"
          size="large"
          style="width: 100%"
          :loading="submitting"
          :disabled="!addressId"
          @click="submit"
        >
          提交订单并模拟支付
        </el-button>
        <el-button text style="width: 100%" @click="router.push('/cart')">返回购物车</el-button>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.checkout-page {
  padding: 18px 0 56px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
  font-family: var(--font-mono);
}

h1 {
  margin: 0 0 20px;
}

.layout {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 20px;
  align-items: start;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 18px;
  margin-bottom: 16px;
  box-shadow: var(--shadow-sm);
}

.panel__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.address-empty {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0 4px;
}

.address-empty img {
  width: 112px;
  aspect-ratio: 3 / 2;
  object-fit: contain;
  border-radius: 10px;
}

.address-empty strong,
.address-empty p {
  margin: 0;
}

.address-empty p {
  margin-top: 4px;
}

@media (max-width: 520px) {
  .address-empty {
    align-items: flex-start;
    flex-direction: column;
  }
}

.panel h2 {
  margin: 0 0 12px;
}

.addr {
  width: 100%;
  text-align: left;
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 12px;
  background: #fff;
  margin-bottom: 10px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
  position: relative;
}

.addr.active {
  border-color: var(--brand);
  box-shadow: 0 0 0 2px var(--brand);
  background: var(--brand-soft);
}

.addr .status-tag {
  position: absolute;
  right: 10px;
  top: 10px;
}

.item {
  display: grid;
  grid-template-columns: 56px 1fr auto;
  gap: 12px;
  align-items: center;
  padding: 10px 0;
  border-top: 1px solid var(--border-light);
}

.item:first-of-type {
  border-top: 0;
}

.item img {
  width: 56px;
  height: 56px;
  object-fit: cover;
  border: 1px solid var(--border);
  border-radius: 6px;
}

.item p {
  margin: 4px 0 0;
}

.mono {
  font-family: var(--font-mono);
  font-weight: 600;
}

.sticky {
  position: sticky;
  top: 80px;
}

.row {
  display: flex;
  justify-content: space-between;
  margin-bottom: 10px;
  color: var(--ink-secondary);
}

.total {
  margin: 16px 0;
  padding-top: 12px;
  border-top: 1px solid var(--border);
  color: var(--ink);
}

.total strong {
  font-size: 22px;
  color: var(--action);
  font-family: var(--font-mono);
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .sticky {
    position: static;
  }
}
</style>
