<script setup lang="ts">
/** 结算页面以预览 token 和幂等键组织建单，金额展示取预览结果；创建成功后进入支付结果页，不自动支付。 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import AppDialog from '@/components/common/AppDialog.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { createAddress, listAddresses } from '@/api/domains/account/account.api'
import { createOrder, previewCheckout } from '@/api/domains/order/order.api'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import type { CheckoutPreview, UserAddress } from '@/types/commerce'
import { isValidPhone, normalizePhone } from '@/utils/account'
import { takeBuyNowSku } from '@/utils/buy-now'
import { createIdempotencyKey } from '@/utils/idempotency'
import { formatYuan } from '@/utils/money'
import { DEMO_REGIONS, formatRegionLabel, regionKey } from '@/utils/regions'
import addressEmptyIllustration from '@/assets/illustrations/ill-address-empty.svg'
import checkoutExpiredIllustration from '@/assets/illustrations/ill-checkout-expired.svg'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const loading = ref(true)
const submitting = ref(false)
const addresses = ref<UserAddress[]>([])
const addressId = ref('')
const remark = ref('')
const preview = ref<CheckoutPreview | null>(null)
const previewExpired = ref(false)
const loadError = ref('')
const traceId = ref<string | undefined>()
const idempotencyKey = ref('')
const skipAddressWatch = ref(true)

const quickAddressOpen = ref(false)
const quickAddressSubmitting = ref(false)
const newAddrForm = reactive({
  receiver: '',
  phone: '',
  regionKey: regionKey(DEMO_REGIONS[0]),
  detail: '',
  addressLabel: '',
  isDefault: false,
})

function openNewAddressDialog() {
  Object.assign(newAddrForm, {
    receiver: '',
    phone: '',
    regionKey: regionKey(DEMO_REGIONS[0]),
    detail: '',
    addressLabel: '',
    isDefault: addresses.value.length === 0,
  })
  quickAddressOpen.value = true
}

/** 保存快捷地址后重读列表并选中新地址；地区使用本地 DEMO_REGIONS 的有限选项，随后更新结算预览。 */
async function handleSaveNewAddress() {
  if (!newAddrForm.receiver.trim() || !newAddrForm.phone.trim() || !newAddrForm.detail.trim()) {
    notify.warning('请填写完整的收件人、电话及详细地址')
    return
  }
  if (!isValidPhone(newAddrForm.phone.trim())) {
    notify.warning('请输入有效的 11 位手机号')
    return
  }
  const reg = DEMO_REGIONS.find((r) => regionKey(r) === newAddrForm.regionKey) || DEMO_REGIONS[0]
  quickAddressSubmitting.value = true
  try {
    const created = await createAddress({
      receiver: newAddrForm.receiver.trim(),
      phone: normalizePhone(newAddrForm.phone.trim()),
      provinceCode: reg.provinceCode,
      cityCode: reg.cityCode,
      districtCode: reg.districtCode,
      detail: newAddrForm.detail.trim(),
      addressLabel: newAddrForm.addressLabel.trim() || undefined,
      isDefault: newAddrForm.isDefault || addresses.value.length === 0,
    })
    addresses.value = await listAddresses()
    addressId.value = created.id
    quickAddressOpen.value = false
    notify.success('地址已添加并选中')
    await refreshPreview()
  } catch (error) {
    notify.error(error instanceof Error ? error.message : '添加地址失败')
  } finally {
    quickAddressSubmitting.value = false
  }
}

const selectedAddress = computed(() => addresses.value.find((item) => item.id === addressId.value))
/** 由商品金额、运费与应付额反推展示优惠差额，不在前端重新制定计价规则。 */
const discountAmount = computed(() => {
  if (!preview.value) return '0.00'
  const goods = Number(preview.value.goodsAmount)
  const freight = Number(preview.value.freightAmount)
  const pay = Number(preview.value.payAmount)
  const discount = goods + freight - pay
  return Number.isFinite(discount) && discount > 0 ? discount.toFixed(2) : '0.00'
})
const canSubmitOrder = computed(
  () =>
    Boolean(preview.value?.ready !== false && preview.value?.previewToken) &&
    Boolean(addressId.value),
)

function asApiError(caught: unknown) {
  return caught instanceof ApiError ? caught : null
}

/** 使用地址重新获取预览；失效行或无商品时返回购物车，成功后替换 token 与金额。 */
async function refreshPreview() {
  if (!addressId.value) {
    preview.value = null
    return
  }
  const next = await previewCheckout(addressId.value)
  if (next.invalidLines.length || next.ready === false) {
    notify.error(
      next.invalidLines.map((item) => item.message).join('；') || '存在不可结算商品',
    )
    await router.replace('/cart')
    return
  }
  if (!next.items.length) {
    notify.warning('没有可结算商品')
    await router.replace('/cart')
    return
  }
  preview.value = next
  previewExpired.value = false
  loadError.value = ''
}

/** 每次整体加载生成一枚新幂等键，读取地址并消费立即购买标记；本次提交重试沿用该键。 */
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
  skipAddressWatch.value = true
  try {
    addresses.value = await listAddresses()
    addressId.value = addresses.value.find((item) => item.isDefault)?.id || addresses.value[0]?.id || ''
    const buyNowSku = takeBuyNowSku()
    if (buyNowSku) {
      await cart.load()
      await cart.selectOnlySku(buyNowSku)
    }
    if (!addressId.value) {
      return
    }
    await refreshPreview()
  } catch (caught) {
    const error = asApiError(caught)
    previewExpired.value = true
    loadError.value = error?.message || (caught instanceof Error ? caught.message : '结算预览失败')
    traceId.value = error?.traceId
  } finally {
    loading.value = false
    skipAddressWatch.value = false
  }
}

/** 跳过初始化选址，后续地址变化触发重新预览；失败清空预览，避免继续使用无效 token。 */
watch(addressId, async (next, prev) => {
  if (skipAddressWatch.value || !next || next === prev || loading.value) return
  loading.value = true
  try {
    await refreshPreview()
  } catch (caught) {
    const error = asApiError(caught)
    previewExpired.value = true
    loadError.value = error?.message || (caught instanceof Error ? caught.message : '结算预览失败')
    traceId.value = error?.traceId
    preview.value = null
  } finally {
    loading.value = false
  }
})

/** 提交预览 token、地址与幂等键；冲突/过期会清空预览并要求重取，其它失败保留当前键便于重试。 */
async function submit() {
  if (!preview.value || submitting.value) return
  if (!addressId.value) {
    notify.warning('请选择收货地址')
    return
  }
  if (!preview.value.previewToken) {
    notify.warning('结算预览不可用，请重新获取')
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
    await router.replace({
      path: `/pay-result/${order.id}`,
      query: { from: 'checkout' },
      state: { order },
    })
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

      <div v-else-if="!addresses.length" class="checkout-layout">
        <section class="checkout-panel checkout-address-empty">
          <img :src="addressEmptyIllustration" alt="" width="160" height="107" />
          <div>
            <strong>还没有收货地址</strong>
            <p>新增地址后才能获取结算预览。</p>
            <button type="button" class="btn btn--text btn--sm" @click="openNewAddressDialog">＋ 使用新地址</button>
          </div>
        </section>
      </div>

      <div v-else-if="preview" class="checkout-layout">
        <div class="checkout-main">
          <section class="checkout-panel" aria-labelledby="checkoutAddressTitle">
            <h2 id="checkoutAddressTitle">收货地址</h2>
            <div class="checkout-addr-grid" role="radiogroup" aria-labelledby="checkoutAddressTitle">
              <label
                v-for="addr in addresses"
                :key="addr.id"
                class="checkout-addr"
                :class="{ 'is-selected': addr.id === addressId }"
              >
                <input v-model="addressId" type="radio" name="checkout-address" :value="addr.id" />
                <div class="checkout-addr__row">
                  <strong>{{ addr.receiverMasked }} {{ addr.phoneMasked }}</strong>
                  <span v-if="addr.isDefault" class="tag tag--green">默认</span>
                </div>
                <p>{{ formatRegionLabel(addr) }} {{ addr.detailMasked }}</p>
              </label>
            </div>
            <button type="button" class="btn btn--text btn--sm checkout-new-addr" @click="openNewAddressDialog">
              ＋ 使用新地址
            </button>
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
            <template v-if="runtimeConfig.VITE_USE_REAL_CHECKOUT_API">
              当前走真实建单与库存预占；提交后请到支付结果页完成模拟支付
              <template v-if="!runtimeConfig.VITE_USE_REAL_ORDER_API">
                （需同时开启 VITE_USE_REAL_ORDER_API，否则刷新后可能无法再次拉取订单）
              </template>
              。
            </template>
          </p>
          <p v-if="selectedAddress" class="checkout-summary__ship">
            收货：{{ selectedAddress.receiverMasked }} {{ selectedAddress.phoneMasked }}
          </p>
          <button
            class="btn btn--cta btn--lg checkout-submit"
            type="button"
            :disabled="submitting || !canSubmitOrder"
            :aria-busy="submitting"
            @click="submit"
          >
            <span v-if="submitting" class="spin" aria-hidden="true" />
            {{ submitting ? '正在创建订单…' : '提交订单' }}
          </button>
        </aside>
      </div>
    </div>

    <!-- 快捷新增收货地址弹窗 -->
    <AppDialog
      v-model="quickAddressOpen"
      title="新增收货地址"
      width="md"
      :busy="quickAddressSubmitting"
      @confirm="handleSaveNewAddress"
    >
      <form class="checkout-addr-modal" @submit.prevent="handleSaveNewAddress">
        <div class="field" style="margin-bottom: 12px">
          <label for="addr-receiver" style="display: block; font-weight: 500; font-size: 13px; margin-bottom: 4px">收件人 <b>*</b></label>
          <input
            id="addr-receiver"
            v-model="newAddrForm.receiver"
            class="input-control"
            required
            placeholder="如：李同学"
            maxlength="32"
            style="width: 100%; box-sizing: border-box; padding: 8px 12px; border: 1px solid var(--line, #d2d2d7); border-radius: 8px"
          />
        </div>
        <div class="field" style="margin-bottom: 12px">
          <label for="addr-phone" style="display: block; font-weight: 500; font-size: 13px; margin-bottom: 4px">联系电话 <b>*</b></label>
          <input
            id="addr-phone"
            v-model="newAddrForm.phone"
            class="input-control"
            required
            placeholder="11 位手机号"
            maxlength="11"
            style="width: 100%; box-sizing: border-box; padding: 8px 12px; border: 1px solid var(--line, #d2d2d7); border-radius: 8px"
          />
        </div>
        <div class="field" style="margin-bottom: 12px">
          <label for="addr-region" style="display: block; font-weight: 500; font-size: 13px; margin-bottom: 4px">所在地区 <b>*</b></label>
          <select
            id="addr-region"
            v-model="newAddrForm.regionKey"
            style="width: 100%; box-sizing: border-box; padding: 8px 12px; border: 1px solid var(--line, #d2d2d7); border-radius: 8px; background: #fff"
          >
            <option v-for="r in DEMO_REGIONS" :key="regionKey(r)" :value="regionKey(r)">
              {{ r.label }}
            </option>
          </select>
        </div>
        <div class="field" style="margin-bottom: 12px">
          <label for="addr-detail" style="display: block; font-weight: 500; font-size: 13px; margin-bottom: 4px">详细地址 <b>*</b></label>
          <input
            id="addr-detail"
            v-model="newAddrForm.detail"
            class="input-control"
            required
            placeholder="街道、楼牌号或学生公寓等"
            maxlength="120"
            style="width: 100%; box-sizing: border-box; padding: 8px 12px; border: 1px solid var(--line, #d2d2d7); border-radius: 8px"
          />
        </div>
        <div class="field" style="margin-bottom: 12px">
          <label for="addr-label" style="display: block; font-weight: 500; font-size: 13px; margin-bottom: 4px">地址标签</label>
          <input
            id="addr-label"
            v-model="newAddrForm.addressLabel"
            class="input-control"
            placeholder="如：家 / 公司 / 学校（选填）"
            maxlength="16"
            style="width: 100%; box-sizing: border-box; padding: 8px 12px; border: 1px solid var(--line, #d2d2d7); border-radius: 8px"
          />
        </div>
        <div class="field-checkbox" style="display: flex; align-items: center; gap: 8px; margin-top: 8px">
          <label style="display: flex; align-items: center; gap: 6px; cursor: pointer; font-size: 13px">
            <input v-model="newAddrForm.isDefault" type="checkbox" />
            <span>设为默认收货地址</span>
          </label>
        </div>
      </form>
      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="quickAddressSubmitting"
          @click="quickAddressOpen = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="quickAddressSubmitting || !newAddrForm.receiver.trim() || !newAddrForm.phone.trim() || !newAddrForm.detail.trim()"
          @click="handleSaveNewAddress"
        >
          {{ quickAddressSubmitting ? '保存中…' : '保存并使用' }}
        </button>
      </template>
    </AppDialog>
  </div>
</template>
