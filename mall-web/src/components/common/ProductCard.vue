<script setup lang="ts">
/** 通用商品摘要卡片，仅展示传入数据并转发查看/加购事件；不自行查询库存或选择 SKU。 */
import { ShoppingCart } from '@element-plus/icons-vue'
import type { ProductSummary } from '@/types/catalog'

defineProps<{
  product: ProductSummary
}>()

const emit = defineEmits<{
  click: []
  addCart: []
}>()

/** 在传入价格字符串前加人民币符号，不做金额重算或精度校正。 */
function formatPrice(price: string) {
  return `¥${price}`
}
</script>

<template>
  <article class="product-card">
    <button
      class="product-card__open"
      type="button"
      :aria-label="'查看商品：' + product.title"
      @click="emit('click')"
    >
      <div class="product-card__media">
        <img :src="product.cover" :alt="product.title" loading="lazy" />
        <span v-if="product.onSale" class="status-tag status-tag--success">限时优惠</span>
      </div>
      <div class="product-card__body">
        <div class="product-card__meta">
          <p class="typo-micro product-card__brand">{{ product.brand }}</p>
          <span class="typo-caption">{{ product.categoryName }}</span>
        </div>
        <h3 class="typo-h3">{{ product.title }}</h3>
      </div>
    </button>
    <div class="product-card__foot">
      <strong class="product-card__price">{{ formatPrice(product.price) }}</strong>
      <el-button
        size="small"
        class="btn-action"
        type="warning"
        :icon="ShoppingCart"
        :aria-label="'加入购物车：' + product.title"
        @click="emit('addCart')"
      >
        加购
      </el-button>
    </div>
  </article>
</template>

<style scoped>
.product-card {
  display: flex;
  flex-direction: column;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  overflow: hidden;
  outline: none;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.product-card:hover,
.product-card:focus-within {
  box-shadow: var(--shadow-md);
  transform: translateY(-4px);
}

.product-card:focus-within {
  box-shadow:
    0 0 0 2px var(--focus),
    var(--shadow-md);
}

.product-card__open {
  display: flex;
  flex: 1;
  flex-direction: column;
  padding: 0;
  text-align: left;
  color: inherit;
  border: 0;
  background: transparent;
  cursor: pointer;
  outline: none;
}

.product-card__media {
  position: relative;
  aspect-ratio: 1 / 1;
  background: var(--bg-muted);
  overflow: hidden;
  border-bottom: 1px solid var(--border-light);
}

.product-card__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.product-card:hover .product-card__media img {
  transform: scale(1.035);
}

.product-card__media .status-tag {
  position: absolute;
  top: 10px;
  left: 10px;
}

.product-card__body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  padding: 14px;
}

.product-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.product-card__brand {
  margin: 0;
  color: var(--brand);
}

.product-card__meta .typo-caption {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-card__body h3 {
  margin: 0;
  min-height: 46px;
  font-size: 15px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.product-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0 14px 14px;
  padding-top: 12px;
  border-top: 1px solid var(--border);
}

.product-card__price {
  font-family: var(--font-en);
  font-size: 20px;
  color: var(--action);
  font-weight: 700;
}

@media (max-width: 560px) {
  .product-card__body {
    padding: 11px;
  }

  .product-card__meta .typo-caption {
    display: none;
  }

  .product-card__body h3 {
    min-height: 42px;
    font-size: 14px;
  }

  .product-card__price {
    font-size: 17px;
  }

  .product-card__foot {
    margin: 0 11px 11px;
  }

  .product-card__foot :deep(.el-button span) {
    display: none;
  }

  .product-card__foot :deep(.el-button) {
    width: 38px;
    min-width: 38px;
    padding-inline: 0;
  }
}
</style>
