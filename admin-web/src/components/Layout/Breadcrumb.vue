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

html.dark .breadcrumb-item.is-current {
  color: #e5e5e5;
}

.separator {
  margin: 0 6px;
  color: var(--line-strong);
}
</style>
