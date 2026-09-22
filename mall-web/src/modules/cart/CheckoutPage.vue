<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import ErrorState from '@/components/common/ErrorState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { listAddresses } from '@/api/domains/account/account.api'
import { createOrder, previewCheckout } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import type { Address, CheckoutPreview } from '@/types/commerce'
import { maskPhone } from '@/utils/account'
import { takeBuyNowSku } from '@/utils/buy-now'
import { createIdempotencyKey } from '@/utils/idempotency'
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
const loadError = ref('')
const traceId = ref<string | undefined>()
const idempotencyKey = ref('')

const selectedAddress = computed(() => addresses.value.find((item) => item.id === addressId.value))
const discountAmount = computed(() => {
  if (!preview.value) return '0.00'
  const goods = Number(preview.value.goodsAmount)
  const freight = Number(preview.value.freightAmount)
  const pay = Number(preview.value.payAmount)
  const discount = goods + freight - pay
  return Number.isFinite(discount) && discount > 0 ? discount.toFixed(2) : '0.00'
})

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

async function load() {
  if (!auth.isLoggedIn) {
    await router.replace({ path: '/login', query: { returnUrl: '/checkout' } })
    return
  }
  loading.value = true
  previewExpired.value = false
  loadError.value = ''
  traceId.value = undefined
  preview.value = null
  idempotencyKey.value = createIdempotencyKey()
  try {
    addresses.value = await listAddresses()
    addressId.value = addresses.value.find((item) => item.isDefault)?.id || addresses.value[0]?.id || ''
    const buyNowSku = takeBuyNowSku()
    if (buyNowSku) {
      await cart.load()
      await cart.selectOnlySku(buyNowSku)
    }
    const next = await previewCheckout()
    if (next.invalidLines.length) {
      notify.error(next.invalidLines.map((item) => item.message).join('；'))
      await router.replace('/cart')
      return
    }
    if (!next.items.length) {
      notify.warning('没有可结算商品')
      await router.replace('/cart')
      return
    }
    preview.value = next
  } catch (caught) {
    const error = asApiError(caught)
    previewExpired.value = true
    loadError.value = error?.message || (caught instanceof Error ? caught.message : '结算预览失败')
    traceId.value = error?.traceId
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!preview.value || submitting.value) return
  if (!addressId.value) {
    notify.warning('请选择收货地址')
    return
  }
  submitting.value = true
  try {
    const order = await createOrder({
      previewToken: preview.value.previewToken,
      addressId: addressId.value,
      remark: remark.value.trim() || undefined,
      idempotencyKey: idempotencyKey.value,
    })
    await cart.load()
    await router.replace({ path: `/pay-result/${order.id}`, query: { from: 'checkout' } })
  } catch (caught) {
    const error = asApiError(caught)
    const message = error?.message || (caught instanceof Error ? caught.message : '下单失败')
    notify.error(message)
    if (error?.status === 409 || /过期|失效/.test(message)) {
      previewExpired.value = true
      loadError.value = message
      traceId.value = error?.traceId
      preview.value = null
    }
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="checkout-page">
    <div class="wrap">
      <div class="checkout-head">
        <p class="micro">确认订单</p>
        <h1>核对信息并提交</h1>
      </div>

      <PageLoading v-if="loading" text="正在服务端重算结算金额…" />

      <ErrorState
        v-else-if="previewExpired"
        title="结算信息需要刷新"
        :description="loadError || '结算预览已过期或暂时不可用，请重新获取最新的商品与金额。'"
        retry-text="重新获取"
        :illustration="checkoutExpiredIllustration"
        illustration-alt="订单摘要与刷新时钟"
        :trace-id="traceId"
        @retry="load"
      >
        <RouterLink class="btn btn--ghost" to="/cart">返回购物车</RouterLink>
      </ErrorState>

      <div v-else-if="preview" class="checkout-layout">
        <div class="checkout-main">
          <section class="checkout-panel" aria-labelledby="checkoutAddressTitle">
            <h2 id="checkoutAddressTitle">收货地址</h2>
            <div v-if="!addresses.length" class="checkout-address-empty">
              <img :src="addressEmptyIllustration" alt="" width="160" height="107" />
              <div>
                <strong>还没有收货地址</strong>
                <p>新增地址后才能提交订单。</p>
                <RouterLink class="btn btn--text btn--sm" to="/account/addresses">＋ 使用新地址</RouterLink>
              </div>
            </div>
            <div v-else class="checkout-addr-grid" role="radiogroup" aria-labelledby="checkoutAddressTitle">
              <label
                v-for="addr in addresses"
                :key="addr.id"
                class="checkout-addr"
                :class="{ 'is-selected': addr.id === addressId }"
              >
                <input v-model="addressId" type="radio" name="checkout-address" :value="addr.id" />
                <div class="checkout-addr__row">
                  <strong>{{ addr.receiver }} {{ maskPhone(addr.phone) }}</strong>
                  <span v-if="addr.isDefault" class="tag tag--green">默认</span>
                </div>
                <p>{{ addr.province }} {{ addr.city }} {{ addr.district }} {{ addr.detail }}</p>
              </label>
            </div>
            <RouterLink v-if="addresses.length" class="btn btn--text btn--sm checkout-new-addr" to="/account/addresses">
              ＋ 使用新地址
            </RouterLink>
          </section>

          <section class="checkout-panel" aria-labelledby="checkoutItemsTitle">
            <h2 id="checkoutItemsTitle">商品清单（服务端已重算价格与库存）</h2>
            <article v-for="item in preview.items" :key="item.skuId" class="checkout-item">
              <img :src="item.cover" :alt="item.title" width="60" height="60" />
              <div>
                <strong>{{ item.title }}</strong>
                <p>{{ item.specsText }} × {{ item.quantity }}</p>
              </div>
              <span>{{ formatYuan(item.amount) }}</span>
            </article>
          </section>

          <section class="checkout-panel" aria-labelledby="checkoutRemarkTitle">
            <h2 id="checkoutRemarkTitle">订单备注（选填）</h2>
            <div class="field" style="margin: 0">
              <input
                id="checkout-remark"
                v-model="remark"
                maxlength="100"
                aria-label="订单备注"
                placeholder="如：放驿站 / 工作日白天配送"
              />
            </div>
          </section>
        </div>

        <aside class="checkout-panel checkout-summary" aria-labelledby="checkoutAmountTitle">
          <h2 id="checkoutAmountTitle">金额明细</h2>
          <div class="checkout-amount">
            <span>商品金额</span>
            <span>{{ formatYuan(preview.goodsAmount) }}</span>
          </div>
          <div class="checkout-amount">
            <span>运费</span>
            <span>{{ formatYuan(preview.freightAmount) }}</span>
          </div>
          <div class="checkout-amount checkout-amount--discount">
            <span>优惠</span>
            <span>{{ Number(discountAmount) > 0 ? `-${formatYuan(discountAmount)}` : formatYuan('0.00') }}</span>
          </div>
          <div class="checkout-amount checkout-amount--total">
            <span>应付合计</span>
            <b>{{ formatYuan(preview.payAmount) }}</b>
          </div>
          <p class="notice notice--info">
            提交后请在 30 分钟内完成支付，超时订单自动取消并释放库存。本订单提交具备幂等保护，重复点击不会生成重复订单。
          </p>
          <p v-if="selectedAddress" class="checkout-summary__ship">
            收货：{{ selectedAddress.receiver }} {{ maskPhone(selectedAddress.phone) }}
          </p>
          <button
            class="btn btn--cta btn--lg checkout-submit"
            type="button"
            :disabled="submitting || !addressId"
            :aria-busy="submitting"
            @click="submit"
          >
            <span v-if="submitting" class="spin" aria-hidden="true" />
            {{ submitting ? '正在创建订单…' : '提交订单' }}
          </button>
        </aside>
      </div>
    </div>
  </div>
</template>
