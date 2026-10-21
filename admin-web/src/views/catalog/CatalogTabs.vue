<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const activeTab = computed<'categories' | 'brands' | 'attributes'>(() => {
  const path = route.path
  if (path.includes('/catalog/brands')) return 'brands'
  if (path.includes('/catalog/attributes')) return 'attributes'
  return 'categories'
})
</script>

<template>
  <div class="tabs catalog-tabs" role="tablist" aria-label="商品与目录标签页" style="margin-bottom: 16px">
    <RouterLink
      to="/catalog/categories"
      class="tab-item"
      :class="{ active: activeTab === 'categories' }"
      role="tab"
      :aria-selected="activeTab === 'categories'"
    >
      分类树
    </RouterLink>
    <RouterLink
      to="/catalog/brands"
      class="tab-item"
      :class="{ active: activeTab === 'brands' }"
      role="tab"
      :aria-selected="activeTab === 'brands'"
    >
      品牌
    </RouterLink>
    <RouterLink
      to="/catalog/attributes"
      class="tab-item"
      :class="{ active: activeTab === 'attributes' }"
      role="tab"
      :aria-selected="activeTab === 'attributes'"
    >
      属性模板
    </RouterLink>
  </div>
</template>
