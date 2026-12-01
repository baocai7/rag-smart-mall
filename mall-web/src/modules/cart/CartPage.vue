<script setup lang="ts">
/** 购物车页面组织登录后合并、商品选择与数量修改；金额为购物车估算，结算时仍需获取预览。 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import ConfirmActionDialog from '@/components/common/ConfirmActionDialog.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import type { CartLine } from '@/types/commerce'
import { formatYuan } from '@/utils/money'
import cartEmptyIllustration from '@/assets/illustrations/ill-cart-empty.svg'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const busy = ref(false)
const pendingRemove = ref<CartLine | null>(null)
const mergeNote = ref('')
const realCart = computed(() => runtimeConfig.VITE_USE_REAL_CART_API)
const needsLoginForCart = computed(() => realCart.value && !auth.isLoggedIn)

const validLines = computed(() => cart.lines.filter((line) => !line.issue))
const invalidLines = computed(() => cart.lines.filter((line) => line.issue))
const allSelected = computed(
  () => validLines.value.length > 0 && validLines.value.every((line) => line.selected),
)
const someSelected = computed(
  () => validLines.value.some((line) => line.selected) && !allSelected.value,
)
const hasInvalidSelected = computed(() => cart.lines.some((line) => line.selected && line.issue))
/** 满 99 的提示依据前端估算金额，仅用于展示；实际运费以结算预览为准。 */
const meetsFreeShipping = computed(
  () => cart.selectedCount > 0 && Number(cart.estimateAmount) >= 99,
)

function lowStockHint(line: CartLine) {
  return typeof line.stockHint === 'number' && line.stockHint > 0 && line.stockHint <= 5
    ? line.stockHint
    : null
}

function showNoCoupon() {
  notify.info('暂无可用优惠券')
}

/** 已登录时先尝试合并游客车，再加载当前购物车和合并说明；请求失败继续交由 store/调用链处理。 */
onMounted(async () => {
  if (auth.isLoggedIn) await cart.mergeGuestIfNeeded()
  await cart.load()
  if (auth.isLoggedIn) mergeNote.value = cart.readMergeNote() || ''
})

function lineAmount(line: CartLine) {
  return (Number(line.unitPrice) * line.quantity).toFixed(2)
}

/** 用户数量取整后限制在 1–99，再提交 store；finally 释放本页忙碌态。 */
async function onQty(skuId: string, quantity: number) {
  const next = Math.min(99, Math.max(1, Math.round(quantity)))
  busy.value = true
  try {
    await cart.updateQty(skuId, next)
  } finally {
    busy.value = false
  }
}

function onQtyInput(line: CartLine, event: Event) {
  const value = Number((event.target as HTMLInputElement).value)
  if (!Number.isFinite(value)) return
  void onQty(line.skuId, value)
}

async function onToggle(skuId: string, selected: boolean) {
  await cart.toggleSelect(skuId, selected)
}

/** 先调用全选，再逐行取消已选中的失效商品；这是多次操作，失败可能只完成其中一部分。 */
async function onSelectAll(selected: boolean) {
  busy.value = true
  try {
    await cart.selectAll(selected)
    if (selected) {
      for (const line of cart.lines.filter((item) => item.issue && item.selected)) {
        await cart.toggleSelect(line.skuId, false)
      }
    }
  } finally {
    busy.value = false
  }
}

async function confirmRemove() {
  const line = pendingRemove.value
  if (!line) return
  busy.value = true
  try {
    await cart.remove(line.skuId)
    pendingRemove.value = null
    notify.success('已移出购物车')
  } finally {
    busy.value = false
  }
}

/** 按当前失效列表逐项移除，失败会终止后续项；没有批量事务或部分回滚。 */
async function clearInvalid() {
  busy.value = true
  try {
    for (const line of invalidLines.value) {
      await cart.remove(line.skuId)
    }
    notify.success('已清除失效商品')
  } finally {
    busy.value = false
  }
}

/** 登录、已选数量与失效行检查只提供进入结算前的提示，库存和价格仍由结算接口再次判断。 */
function goCheckout() {
  if (!auth.isLoggedIn) {
    void router.push({ path: '/login', query: { returnUrl: '/checkout' } })
    return
  }
  if (!cart.selectedCount) {
    notify.warning('请先勾选商品')
    return
  }
  if (hasInvalidSelected.value) {
    notify.error('勾选商品存在下架或库存问题，请先处理')
    return
  }
  void router.push('/checkout')
}
</script>

<template>
  <div class="cart-page">
    <div class="wrap">
      <div class="cart-page-head">
        <div>
          <h1>购物车</h1>
          <p>
            已选择 <strong>{{ cart.selectedCount }}</strong> 件商品
            <template v-if="needsLoginForCart"> · 服务端购物车需登录后使用</template>
            <template v-else-if="!auth.isLoggedIn"> · 当前为游客临时车，结算前需登录合并</template>
          </p>
        </div>
        <label v-if="validLines.length" class="cart-check-all">
          <input
            type="checkbox"
            :checked="allSelected"
            :indeterminate="someSelected"
            :disabled="busy"
            @change="onSelectAll(($event.target as HTMLInputElement).checked)"
          />
          <span>全选</span>
        </label>
      </div>

      <PageLoading v-if="cart.loading" />

      <EmptyState
        v-else-if="!cart.lines.length"
        :title="needsLoginForCart ? '请先登录查看购物车' : '购物车是空的'"
        :description="
          needsLoginForCart
            ? '真实购物车旁路下不使用游客临时车；游客合并仍为 P1。'
            : '去首页挑几件可售商品吧。'
        "
        :action-text="needsLoginForCart ? '去登录' : '去逛逛'"
        :illustration="cartEmptyIllustration"
        illustration-alt="购物车为空，商品卡正靠近购物车"
        @action="
          needsLoginForCart
            ? router.push({ path: '/login', query: { returnUrl: '/cart' } })
            : router.push('/')
        "
      />

      <div v-else class="cart-layout">
        <div class="cart-content">
          <section v-if="validLines.length" class="cart-list" aria-labelledby="cartStoreTitle">
            <div class="cart-list__store">
              <div>
                <strong id="cartStoreTitle">智购自营</strong>
                <span>官方仓发货</span>
              </div>
              <span class="cart-shipping-state" :class="{ 'is-free': meetsFreeShipping }">
                {{ meetsFreeShipping ? '已满足免运费' : '展示金额以下单页重算为准' }}
              </span>
            </div>
            <div class="cart-table-head" aria-hidden="true">
              <span></span><span></span><span>商品信息</span><span>单价</span><span>数量 / 小计 / 操作</span>
            </div>
            <article v-for="line in validLines" :key="line.id" class="cart-item">
              <label class="cart-item__check">
                <input
                  type="checkbox"
                  :checked="line.selected"
                  :aria-label="`选择 ${line.title}`"
                  @change="onToggle(line.skuId, ($event.target as HTMLInputElement).checked)"
                />
              </label>
              <RouterLink class="cart-item__image" :to="`/product/${line.productId}`">
                <img :src="line.cover" :alt="line.title" width="82" height="82" />
              </RouterLink>
              <div class="cart-item__info">
                <RouterLink :to="`/product/${line.productId}`">{{ line.title }}</RouterLink>
                <p>{{ line.brand }} · {{ line.specsText }}</p>
                <span v-if="lowStockHint(line)" class="cart-stock">仅剩 {{ lowStockHint(line) }} 件</span>
                <span v-else class="cart-service">7 天无理由退换</span>
              </div>
              <div class="cart-item__unit">
                <span>单价</span>
                <strong>{{ formatYuan(line.unitPrice) }}</strong>
              </div>
              <div class="cart-item__purchase">
                <div class="qty">
                  <button type="button" :aria-label="`减少${line.title}数量`" :disabled="line.quantity <= 1 || busy" @click="onQty(line.skuId, line.quantity - 1)">−</button>
                  <input :value="line.quantity" inputmode="numeric" :aria-label="`${line.title} 数量`" :disabled="busy" @change="onQtyInput(line, $event)" />
                  <button type="button" :aria-label="`增加${line.title}数量`" :disabled="line.quantity >= 99 || busy" @click="onQty(line.skuId, line.quantity + 1)">＋</button>
                </div>
                <strong class="cart-item__subtotal">{{ formatYuan(lineAmount(line)) }}</strong>
                <button type="button" class="cart-item__remove" @click="pendingRemove = line">删除</button>
              </div>
            </article>
          </section>

          <div v-if="needsLoginForCart" class="cart-merge-note">
            <span aria-hidden="true">i</span>
            <p>
              服务端购物车需登录；游客临时车合并尚未开放（P1）。
              <RouterLink :to="{ path: '/login', query: { returnUrl: '/cart' } }">去登录</RouterLink>
            </p>
          </div>
          <div v-else-if="!auth.isLoggedIn" class="cart-merge-note">
            <span aria-hidden="true">i</span>
            <p>登录后可将临时购物车合并到账号，再进行结算。</p>
          </div>
          <div v-else-if="mergeNote" class="cart-merge-note">
            <span aria-hidden="true">i</span>
            <p>{{ mergeNote }}</p>
          </div>

          <section v-if="invalidLines.length" class="cart-invalid" aria-labelledby="invalidTitle">
            <div class="cart-invalid__head">
              <h2 id="invalidTitle">失效商品</h2>
              <button type="button" :disabled="busy" @click="clearInvalid">清空失效商品</button>
            </div>
            <div v-for="line in invalidLines" :key="line.id" class="cart-invalid__item">
              <span>{{ line.issue === 'OFF_SALE' ? '下架' : '失效' }}</span>
              <img :src="line.cover" :alt="line.title" width="58" height="58" />
              <div>
                <strong>{{ line.title }}</strong>
                <p>{{ line.issueMessage || '无法参与结算' }}</p>
              </div>
              <b>{{ formatYuan(line.unitPrice) }}</b>
            </div>
          </section>
        </div>

        <aside class="cart-summary">
          <div class="cart-summary__head">
            <h2>订单摘要</h2>
            <span><b>{{ cart.selectedCount }}</b> 件商品</span>
          </div>
          <dl class="cart-summary__rows">
            <div>
              <dt>商品金额</dt>
              <dd>{{ formatYuan(cart.estimateAmount) }}</dd>
            </div>
            <div>
              <dt>优惠券</dt>
              <dd>
                <button type="button" @click="showNoCoupon">暂无可用</button>
              </dd>
            </div>
            <div>
              <dt>配送费</dt>
              <dd>{{ meetsFreeShipping ? '¥0.00' : '以下单页为准' }}</dd>
            </div>
          </dl>
          <div v-if="meetsFreeShipping" class="cart-summary__free">
            <span aria-hidden="true">✓</span> 已满足 ¥99 包邮条件
          </div>
          <div class="cart-summary__total">
            <div>
              <span>{{ meetsFreeShipping ? '应付合计' : '应付预估' }}</span>
              <small>{{ meetsFreeShipping ? '含运费' : '成交金额以下单页服务端重算为准' }}</small>
            </div>
            <strong>{{ formatYuan(cart.estimateAmount) }}</strong>
          </div>
          <button
            class="btn btn--cta btn--lg cart-summary__checkout"
            type="button"
            :disabled="!cart.selectedCount || hasInvalidSelected"
            @click="goCheckout"
          >
            去结算 <span>（{{ cart.selectedCount }}）</span>
          </button>
          <p class="cart-summary__hint">商品价格与库存将在提交订单前再次确认</p>
          <RouterLink class="cart-summary__continue" to="/">继续购物 <span aria-hidden="true">→</span></RouterLink>
        </aside>
      </div>
    </div>

    <div v-if="cart.lines.length" class="cart-mobile-bar">
      <div>
        <span>合计</span>
        <strong>{{ formatYuan(cart.estimateAmount) }}</strong>
      </div>
      <button
        class="btn btn--cta"
        type="button"
        :disabled="!cart.selectedCount || hasInvalidSelected"
        @click="goCheckout"
      >
        结算（{{ cart.selectedCount }}）
      </button>
    </div>

    <ConfirmActionDialog
      :model-value="Boolean(pendingRemove)"
      title="移出购物车"
      :description="pendingRemove ? `确认删除「${pendingRemove.title}」？` : ''"
      confirm-text="删除"
      danger
      :busy="busy"
      @update:model-value="(open) => { if (!open) pendingRemove = null }"
      @confirm="confirmRemove"
    />
  </div>
</template>
