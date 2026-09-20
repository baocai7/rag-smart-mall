<script setup lang="ts">
import { computed } from 'vue'
import { UI } from '@/constants/ui'
import AppButton from './AppButton.vue'

interface Props {
  page: number
  pageSize: number
  total: number
  disabled?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  disabled: false,
})

const emit = defineEmits<{
  'update:page': [page: number]
  'update:pageSize': [pageSize: number]
}>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.pageSize))))
const canPrev = computed(() => props.page > 1 && !props.disabled)
const canNext = computed(() => props.page < totalPages.value && !props.disabled)

function go(next: number) {
  const page = Math.min(totalPages.value, Math.max(1, next))
  if (page !== props.page) emit('update:page', page)
}

function changeSize(event: Event) {
  const value = Number((event.target as HTMLSelectElement).value)
  emit('update:pageSize', Math.min(UI.maxPageSize, Math.max(1, value)))
}
</script>

<template>
  <nav class="app-pagination" aria-label="分页">
    <AppButton variant="ghost" size="small" :disabled="!canPrev" @click="go(page - 1)">上一页</AppButton>
    <p>
      第 {{ page }} / {{ totalPages }} 页
      <span>共 {{ total }} 条</span>
    </p>
    <AppButton variant="ghost" size="small" :disabled="!canNext" @click="go(page + 1)">下一页</AppButton>
    <label>
      每页
      <select :value="pageSize" :disabled="disabled" @change="changeSize">
        <option :value="10">10</option>
        <option :value="20">20</option>
        <option :value="50">50</option>
        <option :value="100">100</option>
      </select>
    </label>
  </nav>
</template>

<style scoped>
.app-pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  min-height: 44px;
}

.app-pagination p,
.app-pagination label {
  margin: 0;
  color: var(--muted);
  font-size: 13px;
}

.app-pagination select {
  min-height: 36px;
  margin-left: 6px;
  padding: 0 8px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}
</style>
