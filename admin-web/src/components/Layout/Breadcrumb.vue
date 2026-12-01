<script setup lang="ts">
/**
 * 顶部面包屑导航组件。
 * 根据当前路由 `route.matched` 中配置了 `meta.title` 的层级生成面包屑并支持点击跳转。
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

interface BreadcrumbItem {
  title: string
  path: string
}

const route = useRoute()
const router = useRouter()

/**
 * 计算当前路由对应的面包屑层级列表，过滤掉未设置标题的路由节点。
 */
const breadcrumbs = computed<BreadcrumbItem[]>(() => {
  const matched = route.matched.filter(item => item.meta?.title)
  return matched.map(item => ({
    title: item.meta.title as string,
    path: item.path
  }))
})

/**
 * 点击面包屑项时跳转到对应路由（当前所在路径不重复跳转）。
 * @param item 被点击的面包屑节点
 */
function handleClick(item: BreadcrumbItem) {
  if (item.path && item.path !== route.path) {
    router.push(item.path)
  }
}
</script>

<template>
  <div class="breadcrumb">
    <span
      v-for="(item, index) in breadcrumbs"
      :key="item.path"
      class="breadcrumb-item"
      :class="{ 'is-link': index < breadcrumbs.length - 1, 'is-current': index === breadcrumbs.length - 1 }"
      @click="handleClick(item)"
    >
      {{ item.title }}
      <span v-if="index < breadcrumbs.length - 1" class="separator">/</span>
    </span>
  </div>
</template>

<style scoped>
.breadcrumb {
  display: flex;
  align-items: center;
  font-size: var(--fs-small);
  white-space: nowrap;
}

.breadcrumb-item {
  color: var(--muted);
  transition: color 0.15s ease;
}

.breadcrumb-item.is-link {
  cursor: pointer;
  color: var(--muted);
}

.breadcrumb-item.is-link:hover {
  color: var(--cta-dark);
}

.breadcrumb-item.is-current {
  color: var(--ink);
  font-weight: 500;
}

.separator {
  margin: 0 6px;
  color: var(--line-strong);
}
</style>
