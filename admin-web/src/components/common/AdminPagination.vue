<script setup lang="ts">
/**
 * 受控分页栏：汇总总数、选中数量与 Element Plus 分页事件，不自行请求列表。
 * 兼容 page/currentPage 两种父级绑定，父页面负责接收 change 后更新查询条件。
 */
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    total: number
    page?: number
    currentPage?: number
    pageSize?: number
    pageSizes?: number[]
    layout?: string
    selectedCount?: number
    unitName?: string
    small?: boolean
  }>(),
  {
    page: 1,
    currentPage: undefined,
    pageSize: 20,
    pageSizes: () => [10, 20, 50, 100],
    layout: 'sizes, prev, pager, next, jumper',
    selectedCount: 0,
    unitName: '条',
    small: false,
  },
)

const emit = defineEmits<{
  (e: 'update:page', val: number): void
  (e: 'update:currentPage', val: number): void
  (e: 'update:pageSize', val: number): void
  (e: 'change', payload: { page: number; pageSize: number }): void
}>()

// currentPage 有值时优先；翻页同时通知两种绑定名称和统一的查询事件。
const activeCurrentPage = computed({
  get: () => props.currentPage ?? props.page,
  set: (val: number) => {
    emit('update:page', val)
    emit('update:currentPage', val)
    emit('change', { page: val, pageSize: props.pageSize })
  },
})

// 每页条数变化的 change 事件携带 page=1；页码是否回到首页由父页面接收处理。
const activePageSize = computed({
  get: () => props.pageSize,
  set: (val: number) => {
    emit('update:pageSize', val)
    emit('change', { page: 1, pageSize: val })
  },
})

function handleCurrentChange(val: number) {
  activeCurrentPage.value = val
}

function handleSizeChange(val: number) {
  activePageSize.value = val
}
</script>

<template>
  <div class="admin-pagination-bar">
    <div class="pagination-summary">
      <span class="total-text">
        共 <strong class="num">{{ total }}</strong> {{ unitName.endsWith('数据') || unitName.endsWith('条') ? unitName : `${unitName}数据` }}
      </span>
      <span v-if="selectedCount > 0" class="selection-pill">
        已选择 <strong>{{ selectedCount }}</strong> 项
      </span>
    </div>

    <div class="pagination-controls">
      <el-pagination
        v-model:current-page="activeCurrentPage"
        v-model:page-size="activePageSize"
        :page-sizes="pageSizes"
        :total="total"
        :layout="layout"
        :small="small"
        background
        @current-change="handleCurrentChange"
        @size-change="handleSizeChange"
      />
    </div>
  </div>
</template>

<style scoped>
.admin-pagination-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 10px 16px;
  background: #ffffff;
  border-top: 1px solid var(--border-color, #e2e8f0);
  border-radius: 0 0 8px 8px;
}

.pagination-summary {
  display: flex;
  align-items: center;
  gap: 10px;
}

.total-text {
  font-size: 13px;
  color: #64748b;
}

.total-text .num {
  color: #0f172a;
  font-weight: 600;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, monospace;
}

.selection-pill {
  font-size: 12px;
  background: #eff6ff;
  color: #2563eb;
  padding: 2px 8px;
  border-radius: 4px;
  font-weight: 500;
}

.selection-pill strong {
  font-weight: 700;
}

.pagination-controls :deep(.el-pagination) {
  --el-pagination-button-bg-color: #ffffff;
  --el-pagination-hover-color: var(--primary, #2563eb);
}

.pagination-controls :deep(.el-pagination.is-background .el-pager li:not(.is-disabled).is-active) {
  background-color: var(--primary, #2563eb);
  color: #ffffff;
  font-weight: 600;
  border-radius: 6px;
}

.pagination-controls :deep(.el-pagination.is-background .el-pager li) {
  border-radius: 6px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #334155;
}

.pagination-controls :deep(.el-pagination.is-background .btn-prev),
.pagination-controls :deep(.el-pagination.is-background .btn-next) {
  border-radius: 6px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
}

.pagination-controls :deep(.el-pagination__sizes .el-select) {
  width: 105px;
}

.pagination-controls :deep(.el-pagination__jump) {
  margin-left: 12px;
  font-size: 13px;
  color: #64748b;
}
</style>
