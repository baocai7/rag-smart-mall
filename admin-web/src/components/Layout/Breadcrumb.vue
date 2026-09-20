<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

interface BreadcrumbItem {
  title: string
  path: string
}

const route = useRoute()
const router = useRouter()

const breadcrumbs = computed<BreadcrumbItem[]>(() => {
  const matched = route.matched.filter(item => item.meta?.title)
  return matched.map(item => ({
    title: item.meta.title as string,
    path: item.path
  }))
})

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
  font-size: 13px;
  white-space: nowrap;
}

.breadcrumb-item {
  color: #9ca3af;
  transition: color 0.2s;
}

.breadcrumb-item.is-link {
  cursor: pointer;
  color: #6b7280;
}

.breadcrumb-item.is-link:hover {
  color: var(--el-color-primary);
}

.breadcrumb-item.is-current {
  color: #1f2937;
  font-weight: 500;
}

html.dark .breadcrumb-item.is-current {
  color: #e5e5e5;
}

.separator {
  margin: 0 6px;
  color: #d1d5db;
}
</style>
