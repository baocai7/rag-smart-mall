<script setup lang="ts">
/** 目录与搜索共用商品卡片；标题按关键词拆分高亮，价格只作展示，加购事件交由父页处理。 */
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import type { ProductSummary } from '@/types/catalog'
import { displayPrice, highlightParts } from '@/utils/catalog'

const props = defineProps<{
  product: ProductSummary
  highlight?: string
  adding?: boolean
}>()

const emit = defineEmits<{
  addCart: []
}>()

const titleParts = computed(() => highlightParts(props.product.title, props.highlight || ''))
const priceLabel = computed(() => displayPrice(props.product.price))
</script>

<template>
  <article class="catalog-card" :class="{ 'catalog-card--unavailable': !product.onSale }">
    <RouterLink class="catalog-card__media" :to="`/product/${product.id}`">
      <img :src="product.cover" :alt="product.title" width="640" height="427" loading="lazy" />
      <span v-if="!product.onSale" class="catalog-badge catalog-badge--muted">已下架</span>
    </RouterLink>
    <div class="catalog-card__body">
      <span class="catalog-card__brand">{{ product.brand }}</span>
      <h2>
        <RouterLink :to="`/product/${product.id}`">
          <template v-for="(part, index) in titleParts" :key="`${part.text}-${index}`">
            <b v-if="part.hit">{{ part.text }}</b>
            <template v-else>{{ part.text }}</template>
          </template>
        </RouterLink>
      </h2>
      <p>{{ product.subtitle || product.categoryName }}</p>
      <div class="catalog-card__foot">
        <strong><small>¥</small>{{ priceLabel }}</strong>
        <button
          class="add-cart"
          type="button"
          :disabled="adding || !product.onSale"
          :aria-label="product.onSale ? `将${product.title}加入购物车` : `${product.title}暂不可售`"
          title="加入购物车"
          @click="emit('addCart')"
        />
      </div>
    </div>
  </article>
</template>
