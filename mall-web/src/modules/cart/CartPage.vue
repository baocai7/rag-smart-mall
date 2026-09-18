<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import EmptyState from '@/components/common/EmptyState.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { formatYuan } from '@/utils/money'
import cartEmptyIllustration from '@/assets/illustrations/ill-cart-empty.svg'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const busy = ref(false)

const allSelected = computed({
  get: () => cart.lines.length > 0 && cart.lines.every((l) => l.selected),
  set: async (v: boolean) => {
    busy.value = true
    try {
      await cart.selectAll(v)
    } finally {
      busy.value = false
    }
  },
})

const hasInvalidSelected = computed(() =>
  cart.lines.some((l) => l.selected && l.issue),
)

onMounted(async () => {
  if (auth.isLoggedIn) await cart.mergeGuestIfNeeded()
  await cart.load()
})

async function onQty(lineId: string, quantity: number | undefined) {
  if (!quantity) return
  busy.value = true
  try {
    await cart.updateQty(lineId, quantity)
  } finally {
    busy.value = false
  }
}

async function onToggle(lineId: string, selected: boolean) {
  await cart.toggleSelect(lineId, selected)
}

async function onRemove(lineId: string) {
  await ElMessageBox.confirm('确认删除该商品？', '删除', { type: 'warning' })
  await cart.remove(lineId)
  ElMessage.success('已删除')
}

function goCheckout() {
  if (!auth.isLoggedIn) {
    router.push({ path: '/login', query: { returnUrl: '/checkout' } })
    return
  }
  if (!cart.selectedCount) {
    ElMessage.warning('请先勾选商品')
    return
  }
  if (hasInvalidSelected.value) {
    ElMessage.error('勾选商品存在下架或库存问题，请先处理')
    return
  }
  router.push('/checkout')
}
</script>

<template>
  <div class="page-container cart-page">
    <p class="typo-caption eyebrow">购物车</p>
    <h1 class="typo-h1">购物车</h1>
    <p class="typo-caption tip">
      列表金额为展示估算；成交金额以下单页服务端重算为准。
      <template v-if="!auth.isLoggedIn">当前为游客临时车，结算前需登录合并。</template>
    </p>

    <PageLoading v-if="cart.loading" />

    <EmptyState
      v-else-if="!cart.lines.length"
      title="购物车是空的"
      description="去首页挑几件可售商品吧。"
      action-text="去逛逛"
      :illustration="cartEmptyIllustration"
      illustration-alt="购物车为空，商品卡正靠近购物车"
      @action="router.push('/')"
    />

    <template v-else>
      <div class="table">
        <div class="table__head">
          <span>选择</span>
          <span>商品</span>
          <span>单价</span>
          <span>数量</span>
          <span>小计</span>
          <span>操作</span>
        </div>

        <div
          v-for="line in cart.lines"
          :key="line.id"
          class="table__row"
          :class="{ 'is-invalid': line.issue }"
        >
          <el-checkbox
            :model-value="line.selected"
            @change="(v: boolean | string | number) => onToggle(line.id, Boolean(v))"
          />
          <div class="product">
            <img :src="line.cover" :alt="line.title" />
            <div>
              <strong>{{ line.title }}</strong>
              <p class="typo-caption">{{ line.brand }} · {{ line.specsText }}</p>
              <p v-if="line.issueMessage" class="issue">{{ line.issueMessage }}</p>
            </div>
          </div>
          <span class="mono">{{ formatYuan(line.unitPrice) }}</span>
          <el-input-number
            :model-value="line.quantity"
            :min="1"
            :max="99"
            size="small"
            @change="(v: number | undefined) => onQty(line.id, v)"
          />
          <span class="mono">{{ formatYuan(Number(line.unitPrice) * line.quantity) }}</span>
          <el-button text type="danger" @click="onRemove(line.id)">删除</el-button>
        </div>
      </div>

      <div class="bar">
        <el-checkbox v-model="allSelected" :disabled="busy">全选</el-checkbox>
        <span class="typo-caption">已选 {{ cart.selectedCount }} 件</span>
        <div class="bar__right">
          <div>
            <strong>应付预估 {{ formatYuan(cart.estimateAmount) }}</strong>
            <p class="typo-caption">以下单页重算为准</p>
          </div>
          <el-button class="btn-action" type="warning" size="large" @click="goCheckout">
            去结算
          </el-button>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.cart-page {
  padding: 18px 0 112px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
  font-family: var(--font-mono);
}

h1 {
  margin: 0 0 8px;
}

.tip {
  margin: 0 0 20px;
}

.table {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.table__head,
.table__row {
  display: grid;
  grid-template-columns: 56px 1.6fr 100px 120px 100px 80px;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
}

.table__head {
  background: var(--bg-muted);
  font-size: var(--fs-caption);
  color: var(--ink-secondary);
  font-family: var(--font-sans);
  font-weight: 700;
}

.table__row {
  border-top: 1px solid var(--border-light);
}

.table__row.is-invalid {
  background: #fef2f2;
  box-shadow: inset 3px 0 0 var(--danger);
}

.product {
  display: flex;
  gap: 12px;
  align-items: center;
}

.product img {
  width: 72px;
  height: 72px;
  object-fit: cover;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--bg-muted);
}

.product strong {
  display: block;
  margin-bottom: 4px;
}

.product p {
  margin: 0;
}

.issue {
  color: var(--danger) !important;
  margin-top: 4px !important;
}

.mono {
  font-family: var(--font-mono);
  font-weight: 600;
}

.bar {
  position: sticky;
  bottom: 0;
  margin-top: 16px;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 18px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-md);
}

.bar__right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 16px;
}

.bar__right p {
  margin: 2px 0 0;
}

@media (max-width: 900px) {
  .table__head {
    display: none;
  }

  .table__row {
    grid-template-columns: 36px minmax(0, 1fr) auto;
    grid-template-areas:
      'check product remove'
      'check quantity subtotal';
    gap: 10px;
    padding: 14px 12px;
  }

  .table__row > :nth-child(1) {
    grid-area: check;
    align-self: start;
    margin-top: 8px;
  }

  .table__row > :nth-child(2) {
    grid-area: product;
    min-width: 0;
  }

  .table__row > :nth-child(3) {
    display: none;
  }

  .table__row > :nth-child(4) {
    grid-area: quantity;
    justify-self: start;
  }

  .table__row > :nth-child(5) {
    grid-area: subtotal;
    justify-self: end;
  }

  .table__row > :nth-child(6) {
    grid-area: remove;
    align-self: start;
  }

  .product img {
    width: 64px;
    height: 64px;
  }

  .bar {
    position: fixed;
    left: 16px;
    right: 16px;
    bottom: 12px;
    z-index: 50;
    flex-wrap: wrap;
    gap: 10px;
    padding: 12px;
  }

  .bar__right {
    width: 100%;
    margin-left: 0;
    justify-content: space-between;
    gap: 10px;
  }

  .bar__right strong {
    font-size: 14px;
  }

  .bar__right :deep(.el-button) {
    flex: 0 0 auto;
  }
}
</style>
