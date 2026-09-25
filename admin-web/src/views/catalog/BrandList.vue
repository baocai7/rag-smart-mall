<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { adminBrandApi } from '@/api/admin-brand'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type { AdminBrandResponse } from '@/api/admin-brand'

const loading = ref(false)
const brands = ref<AdminBrandResponse[]>([])
/** 顶部能力说明条是否可见（用户可关闭） */
const alertVisible = ref(true)

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/** 加载品牌列表；失败只提示，不抛给调用方，避免炸页面 */
async function loadBrands(): Promise<void> {
  loading.value = true
  try {
    brands.value = await adminBrandApi.listBrands()
  } catch (error) {
    console.error('[catalog] 加载品牌列表失败：', error)
    notifyError(error, '加载品牌列表失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadBrands()
})
</script>

<template>
  <div class="brand-page">
    <div class="page-card">
      <div class="page-header">
        <div class="page-header-text">
          <h2 class="page-title">品牌管理</h2>
          <p class="page-desc">查看品牌列表及其关联商品数，当前仅支持只读查看。</p>
        </div>
        <el-tooltip content="后端尚未开放该接口" placement="top">
          <span class="add-brand-wrapper">
            <el-button type="primary" disabled>新增品牌</el-button>
          </span>
        </el-tooltip>
      </div>

      <el-alert
        v-if="alertVisible"
        class="page-alert"
        type="info"
        show-icon
        title="品牌当前仅支持查看"
        description="新增 / 编辑 / 删除接口待后端开放，界面上暂不提供对应操作。"
        @close="alertVisible = false"
      />

      <el-table
        v-loading="loading"
        :data="brands"
        row-key="id"
        border
        stripe
        style="width: 100%"
      >
        <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip />
        <el-table-column prop="name" label="品牌名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="description" label="描述" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.description || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" align="center" />
        <el-table-column prop="productCount" label="商品数" width="100" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="90" align="center" />

        <template #empty>
          <el-empty description="暂无品牌数据" />
        </template>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.brand-page {
  padding: 16px;
}

.page-card {
  background: var(--el-bg-color, #fff);
  border-radius: 6px;
  padding: 16px 20px 20px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.page-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--el-text-color-primary, #303133);
}

.page-desc {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
}

.page-alert {
  margin-bottom: 16px;
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.add-brand-wrapper {
  display: inline-flex;
}
</style>
