<script setup lang="ts">
/**
 * 分类、品牌与属性维护共用的路由标签栏。
 * 激活项由当前路径计算；未匹配品牌或属性路径时显示分类标签。
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Icon } from '@iconify/vue'

const route = useRoute()

const activeTab = computed<'categories' | 'brands' | 'attributes'>(() => {
  const path = route.path
  if (path.includes('/catalog/brands')) return 'brands'
  if (path.includes('/catalog/attributes')) return 'attributes'
  return 'categories'
})
</script>

<template>
  <div class="catalog-nav" role="tablist" aria-label="商品与目录标签页">
    <RouterLink
      to="/catalog/categories"
      class="catalog-tab-btn"
      :class="{ active: activeTab === 'categories' }"
      role="tab"
      :aria-selected="activeTab === 'categories'"
    >
      <Icon icon="mdi:file-tree-outline" class="tab-icon" />
      <span>商品分类树</span>
    </RouterLink>
    <RouterLink
      to="/catalog/brands"
      class="catalog-tab-btn"
      :class="{ active: activeTab === 'brands' }"
      role="tab"
      :aria-selected="activeTab === 'brands'"
    >
      <Icon icon="mdi:watermark" class="tab-icon" />
      <span>品牌库</span>
    </RouterLink>
    <RouterLink
      to="/catalog/attributes"
      class="catalog-tab-btn"
      :class="{ active: activeTab === 'attributes' }"
      role="tab"
      :aria-selected="activeTab === 'attributes'"
    >
      <Icon icon="mdi:tune-vertical" class="tab-icon" />
      <span>属性规格模板</span>
    </RouterLink>
  </div>
</template>

<style scoped>
.catalog-nav {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  background: #f1f5f9;
  border-radius: 10px;
  margin-bottom: 20px;
  border: 1px solid var(--line, #e2e8f0);
}

.catalog-tab-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  font-size: 13px;
  font-weight: 500;
  color: var(--muted, #64748b);
  border-radius: 7px;
  text-decoration: none;
  transition: all 0.2s cubic-bezier(0.16, 1, 0.3, 1);
}

.catalog-tab-btn .tab-icon {
  font-size: 16px;
  transition: transform 0.2s ease;
}

.catalog-tab-btn:hover {
  color: var(--ink, #0f172a);
}

.catalog-tab-btn.active {
  background: #ffffff;
  color: var(--cta, #0071e3);
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08), 0 1px 2px rgba(0, 0, 0, 0.04);
}

.catalog-tab-btn.active .tab-icon {
  color: var(--cta, #0071e3);
}

:root[data-theme='dark'] .catalog-nav {
  background: #1e293b;
  border-color: #334155;
}

:root[data-theme='dark'] .catalog-tab-btn.active {
  background: #0f172a;
  color: #38bdf8;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.4);
}

:root[data-theme='dark'] .catalog-tab-btn.active .tab-icon {
  color: #38bdf8;
}
</style>
