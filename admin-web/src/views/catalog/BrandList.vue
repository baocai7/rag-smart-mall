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
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录</span>
        <h1 class="h1">品牌管理</h1>
        <p class="caption">查看品牌列表及其关联商品数，当前仅支持只读查看。</p>
      </div>
      <div class="admin-top__actions">
        <el-tooltip content="后端尚未开放该接口" placement="top">
          <span class="add-brand-wrapper">
            <button type="button" class="btn btn--primary" disabled>＋ 新增品牌</button>
          </span>
        </el-tooltip>
      </div>
    </div>

    <div v-if="alertVisible" class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">品牌当前仅支持查看</div>
        <div class="notice__desc">新增 / 编辑 / 删除接口待后端开放，界面上暂不提供对应操作。</div>
      </div>
      <button class="notice__close" type="button" aria-label="关闭" @click="alertVisible = false">✕</button>
    </div>

    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="brands"
        row-key="id"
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
/* 提示条与表格之间的间距 */
.notice {
  margin-bottom: 16px;
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.add-brand-wrapper {
  display: inline-flex;
}
</style>
